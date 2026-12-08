package io.github.phillmon.selenium.db;

import io.github.phillmon.selenium.assertions.Matchers;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import java.math.BigDecimal;
import java.sql.JDBCType;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertFalse;
import static org.testng.Assert.assertThrows;
import static org.testng.Assert.assertTrue;

/** Exercises the JDBC module against an in-memory H2 database. */
public class DatabaseTest {
    private Database db;

    /** H2 function used by the stored-function test. */
    public static int doubleIt(int value) {
        return value * 2;
    }

    @BeforeMethod
    public void freshDatabase() {
        String name = "t" + System.nanoTime();
        db = Database.connect("jdbc:h2:mem:" + name + ";DB_CLOSE_DELAY=-1", "sa", "");
        db.update("create table orders (id int primary key, status varchar(20), total decimal(10,2))");
        db.batch("insert into orders values (?, ?, ?)", List.of(
                new Object[]{1, "PAID", new BigDecimal("10.50")},
                new Object[]{2, "NEW", new BigDecimal("99.00")}));
    }

    @Test
    public void queriesWithBoundParametersAndChecksFluently() {
        db.query("select id, status, total from orders where status = ?", "PAID")
                .then()
                .hasRowCount(1)
                .hasColumns("ID", "status")
                .column("status", Matchers.equalTo("PAID"))
                .column("total", Matchers.closeTo(10.5, 0.001));
        assertEquals(db.queryScalar("select count(*) from orders"), 2L);
    }

    @Test
    public void parametersCannotInjectSql() {
        QueryResult result = db.query("select * from orders where status = ?", "PAID' or '1'='1");
        assertTrue(result.isEmpty());
        assertEquals(db.query("select * from orders").rowCount(), 2);
    }

    @Test
    public void rowAccessorsConvertTypesAndIgnoreColumnCase() {
        Row row = db.query("select * from orders where id = ?", 2).single();
        assertEquals(row.getInt("ID"), Integer.valueOf(2));
        assertEquals(row.getString("Status"), "NEW");
        assertEquals(row.getBigDecimal("total"), new BigDecimal("99.00"));
        assertThrows(IllegalArgumentException.class, () -> row.get("missing"));
    }

    @Test
    public void transactionRollsBackOnFailure() {
        assertThrows(IllegalStateException.class, () -> db.inTransaction(tx -> {
            tx.update("update orders set status = ? where id = ?", "VOID", 1);
            throw new IllegalStateException("boom");
        }));
        assertEquals(db.query("select status from orders where id = 1").single().getString("status"), "PAID");
    }

    @Test
    public void transactionCommitsOnSuccess() {
        int changed = db.inTransaction(tx -> tx.update("update orders set status = ? where id = ?", "SHIPPED", 2));
        assertEquals(changed, 1);
        assertEquals(db.query("select status from orders where id = 2").single().getString("status"), "SHIPPED");
    }

    @Test
    public void rollbackAfterNeverKeepsTestData() {
        db.rollbackAfter(tx -> {
            tx.update("insert into orders values (?, ?, ?)", 3, "TEMP", BigDecimal.ONE);
            assertEquals(tx.query("select * from orders").rowCount(), 3);
        });
        assertEquals(db.query("select * from orders").rowCount(), 2);
    }

    @Test
    public void maxRowsTruncatesLargeResults() {
        QueryResult result = db.withMaxRows(1).query("select * from orders order by id");
        assertEquals(result.rowCount(), 1);
        assertTrue(result.isTruncated());
    }

    @Test
    public void awaitPollsUntilTheConditionHolds() {
        CompletableFuture.runAsync(() -> db.update("update orders set status = ? where id = ?", "PAID", 2),
                CompletableFuture.delayedExecutor(300, TimeUnit.MILLISECONDS));
        QueryResult result = db.await("select status from orders where id = ?", 2)
                .atMost(Duration.ofSeconds(5)).pollEvery(Duration.ofMillis(50))
                .until(r -> "PAID".equals(r.single().getString("status")));
        assertFalse(result.isEmpty());
    }

    @Test
    public void awaitFailsWithTheLastResult() {
        AssertionError error = expectThrows(() -> db.await("select * from orders where id = ?", 99)
                .atMost(Duration.ofMillis(200)).pollEvery(Duration.ofMillis(50)).untilAnyRow());
        assertTrue(error.getMessage().contains("1 parameter(s) bound"), error.getMessage());
        assertFalse(error.getMessage().contains("99"), "parameter values must not reach messages");
    }

    @Test
    public void callsStoredFunctions() {
        db.update("create alias double_it for '" + DatabaseTest.class.getName() + ".doubleIt'");
        // H2 returns a function's value as a result set; databases with OUT parameters use returns(...)
        Object value = db.call("double_it").in(21).execute().resultSet().scalar();
        assertEquals(((Number) value).intValue(), 42);
        assertEquals(db.call("f").returns(JDBCType.INTEGER).in(1).sql(), "{? = call f(?)}");
    }

    @Test
    public void rejectsUnsafeProcedureNames() {
        assertThrows(IllegalArgumentException.class, () -> db.call("x; drop table orders"));
        assertThrows(IllegalArgumentException.class, () -> db.call("a.b.c.d"));
        assertEquals(db.call("billing.close_month").in(1).out(JDBCType.INTEGER).sql(), "{call billing.close_month(?, ?)}");
    }

    @Test
    public void refusesSqlFilesOutsideTheClasspathRoot() {
        assertThrows(IllegalArgumentException.class, () -> db.queryFile("../secrets.sql"));
    }

    private static AssertionError expectThrows(Runnable runnable) {
        try {
            runnable.run();
        } catch (AssertionError e) {
            return e;
        }
        throw new AssertionError("expected an AssertionError");
    }
}
