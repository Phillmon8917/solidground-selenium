package io.github.phillmon.selenium.db;

import io.github.phillmon.selenium.utils.env.EnvLoader;
import io.github.phillmon.selenium.utils.logging.LoggerUtil;
import io.github.phillmon.selenium.utils.timeout.TimeoutUtil;

import javax.sql.DataSource;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Talks to a test database through plain JDBC: queries, updates, batches,
 * stored procedures, transactions, and waiting for data that a UI action
 * writes asynchronously. Works with any database that has a JDBC driver
 * (PostgreSQL, MySQL, SQL Server, Oracle, H2 and so on); add the driver
 * to your project.
 *
 * <pre>{@code
 * Database db = Database.fromEnv("APP_DB"); // APP_DB_URL, APP_DB_USER, APP_DB_PASSWORD
 * db.query("select * from orders where customer_id = ?", customerId).then().hasRowCount(2);
 * db.call("refresh_totals").in(customerId).out(java.sql.JDBCType.INTEGER).execute();
 * db.await("select status from orders where id = ?", orderId)
 *   .until(r -> "PAID".equals(r.single().getString("status")));
 * }</pre>
 *
 * <h2>Safety</h2>
 * <ul>
 *   <li>Values are always bound as parameters, never joined into SQL, so they cannot inject SQL.</li>
 *   <li>Every statement has a time limit (30 s by default) and queries stop reading after
 *       10,000 rows by default, so a bad query cannot hang or exhaust a test run.</li>
 *   <li>Logs show the SQL and how many parameters it had, never their values or the password.</li>
 *   <li>Each call uses its own connection unless inside {@link #inTransaction}, so one
 *       {@code Database} can be shared by parallel tests.</li>
 * </ul>
 */
public final class Database {
    private final ConnectionSource source;
    private final Duration queryTimeout;
    private final int maxRows;
    private final ThreadLocal<Connection> transaction = new ThreadLocal<>();

    private Database(ConnectionSource source, Duration queryTimeout, int maxRows) {
        this.source = source;
        this.queryTimeout = queryTimeout;
        this.maxRows = maxRows;
    }

    /** Uses a pooled DataSource, such as HikariCP, which is best for parallel runs. */
    public static Database of(DataSource dataSource) {
        if (dataSource == null) {
            throw new IllegalArgumentException("dataSource must not be null");
        }
        return new Database(dataSource::getConnection, TimeoutUtil.adjust(Duration.ofSeconds(30)), 10_000);
    }

    /** Connects with a JDBC url and credentials, opening a connection per call. */
    public static Database connect(String jdbcUrl, String user, String password) {
        if (jdbcUrl == null || !jdbcUrl.startsWith("jdbc:")) {
            throw new IllegalArgumentException("jdbcUrl must start with jdbc:");
        }
        return new Database(() -> DriverManager.getConnection(jdbcUrl, user, password),
                TimeoutUtil.adjust(Duration.ofSeconds(30)), 10_000);
    }

    /**
     * Connects using {@code <PREFIX>_URL}, {@code <PREFIX>_USER} and
     * {@code <PREFIX>_PASSWORD} from -D flags, environment variables or
     * .env, so credentials never live in test code.
     */
    public static Database fromEnv(String prefix) {
        return connect(EnvLoader.get(prefix + "_URL"), EnvLoader.get(prefix + "_USER"),
                EnvLoader.get(prefix + "_PASSWORD"));
    }

    /** @return a copy with a different per-statement time limit */
    public Database withQueryTimeout(Duration timeout) {
        if (timeout == null || timeout.isNegative() || timeout.isZero()) {
            throw new IllegalArgumentException("timeout must be positive");
        }
        return new Database(source, timeout, maxRows);
    }

    /** @return a copy that reads at most this many rows per query */
    public Database withMaxRows(int maxRows) {
        if (maxRows <= 0) {
            throw new IllegalArgumentException("maxRows must be positive");
        }
        return new Database(source, queryTimeout, maxRows);
    }

    /**
     * Runs a query.
     *
     * @param sql    SQL with {@code ?} placeholders
     * @param params values for the placeholders, in order
     * @return the rows, read into memory
     */
    public QueryResult query(String sql, Object... params) {
        return withConnection(connection -> {
            try (PreparedStatement statement = prepare(connection, sql, params)) {
                statement.setMaxRows(maxRows + 1);
                try (ResultSet rs = statement.executeQuery()) {
                    QueryResult result = read(rs, maxRows);
                    LoggerUtil.info("SQL query returned " + result + ": " + describe(sql, params));
                    return result;
                }
            }
        });
    }

    /** Runs a query kept in a classpath file, such as {@code sql/find-order.sql}. */
    public QueryResult queryFile(String classpathResource, Object... params) {
        return query(loadSql(classpathResource), params);
    }

    /** Runs a query and returns the first column of its only row. */
    public Object queryScalar(String sql, Object... params) {
        return query(sql, params).scalar();
    }

    /**
     * Runs an insert, update, delete or DDL statement.
     *
     * @return how many rows changed
     */
    public int update(String sql, Object... params) {
        return withConnection(connection -> {
            try (PreparedStatement statement = prepare(connection, sql, params)) {
                int changed = statement.executeUpdate();
                LoggerUtil.info("SQL update changed " + changed + " row(s): " + describe(sql, params));
                return changed;
            }
        });
    }

    /** Runs an update kept in a classpath file. */
    public int updateFile(String classpathResource, Object... params) {
        return update(loadSql(classpathResource), params);
    }

    /**
     * Runs one statement many times with different parameters, as one batch.
     *
     * @return the change count of each run
     */
    public int[] batch(String sql, List<Object[]> paramSets) {
        return withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setQueryTimeout(seconds(queryTimeout));
                for (Object[] params : paramSets) {
                    bind(statement, params);
                    statement.addBatch();
                }
                int[] counts = statement.executeBatch();
                LoggerUtil.info("SQL batch ran " + counts.length + " time(s): " + sql);
                return counts;
            }
        });
    }

    /**
     * Starts a stored procedure or function call.
     *
     * @param procedureName a plain or schema-qualified name, such as {@code billing.close_month}
     * @return a builder for the call's parameters
     */
    public ProcedureCall call(String procedureName) {
        return new ProcedureCall(this, procedureName);
    }

    /**
     * Runs work in one transaction: committed if it returns, rolled back
     * if it throws. Calls on this Database made inside, on the same
     * thread, join the transaction.
     */
    public <T> T inTransaction(Function<Database, T> work) {
        if (transaction.get() != null) {
            return work.apply(this);
        }
        try (Connection connection = source.open()) {
            boolean autoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            transaction.set(connection);
            try {
                T result = work.apply(this);
                connection.commit();
                return result;
            } catch (RuntimeException | Error e) {
                connection.rollback();
                throw e;
            } finally {
                transaction.remove();
                connection.setAutoCommit(autoCommit);
            }
        } catch (SQLException e) {
            throw new DatabaseException("Transaction failed", e);
        }
    }

    /** Runs work in a transaction without a result. */
    public void runInTransaction(Consumer<Database> work) {
        inTransaction(db -> {
            work.accept(db);
            return null;
        });
    }

    /**
     * Runs work in a transaction that is always rolled back, so test data
     * written inside never stays in the database.
     */
    public void rollbackAfter(Consumer<Database> work) {
        if (transaction.get() != null) {
            throw new IllegalStateException("rollbackAfter cannot run inside another transaction");
        }
        try (Connection connection = source.open()) {
            boolean autoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            transaction.set(connection);
            try {
                work.accept(this);
            } finally {
                transaction.remove();
                connection.rollback();
                connection.setAutoCommit(autoCommit);
            }
        } catch (SQLException e) {
            throw new DatabaseException("Rolled-back transaction failed", e);
        }
    }

    /**
     * Polls a query until its result passes a check, for data written in
     * the background after a UI action.
     */
    public Await await(String sql, Object... params) {
        return new Await(sql, params);
    }

    /** Polls a query until a condition holds or the time runs out. */
    public final class Await {
        private final String sql;
        private final Object[] params;
        private Duration timeout = TimeoutUtil.adjust(Duration.ofSeconds(30));
        private Duration interval = Duration.ofMillis(500);

        private Await(String sql, Object[] params) {
            this.sql = sql;
            this.params = params.clone();
        }

        public Await atMost(Duration timeout) {
            this.timeout = timeout;
            return this;
        }

        public Await pollEvery(Duration interval) {
            this.interval = interval;
            return this;
        }

        /** @return the first result that passed */
        public QueryResult until(Predicate<QueryResult> condition) {
            long deadline = System.nanoTime() + timeout.toNanos();
            QueryResult last = null;
            RuntimeException lastError = null;
            while (true) {
                try {
                    last = query(sql, params);
                    if (condition.test(last)) {
                        return last;
                    }
                    lastError = null;
                } catch (RuntimeException e) {
                    lastError = e;
                }
                if (System.nanoTime() >= deadline) {
                    AssertionError error = new AssertionError("Condition not met within " + timeout + " for "
                            + describe(sql, params) + "; last result: " + last);
                    if (lastError != null) {
                        error.initCause(lastError);
                    }
                    throw error;
                }
                try {
                    Thread.sleep(interval.toMillis());
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new DatabaseException("Interrupted while waiting for " + describe(sql, params), e);
                }
            }
        }

        /** Waits until the query returns at least one row. */
        public QueryResult untilAnyRow() {
            return until(r -> !r.isEmpty());
        }

        /** Waits until the query returns no rows. */
        public QueryResult untilNoRows() {
            return until(QueryResult::isEmpty);
        }
    }

    // ---- internals ------------------------------------------------------

    @FunctionalInterface
    interface ConnectionSource {
        Connection open() throws SQLException;
    }

    @FunctionalInterface
    interface SqlWork<T> {
        T run(Connection connection) throws SQLException;
    }

    <T> T withConnection(SqlWork<T> work) {
        Connection joined = transaction.get();
        try {
            if (joined != null) {
                return work.run(joined);
            }
            try (Connection connection = source.open()) {
                return work.run(connection);
            }
        } catch (SQLException e) {
            throw new DatabaseException("Database call failed (SQLState " + e.getSQLState() + ", code "
                    + e.getErrorCode() + "): " + e.getMessage(), e);
        }
    }

    PreparedStatement prepare(Connection connection, String sql, Object[] params) throws SQLException {
        if (sql == null || sql.isBlank()) {
            throw new IllegalArgumentException("sql must not be blank");
        }
        PreparedStatement statement = connection.prepareStatement(sql);
        try {
            statement.setQueryTimeout(seconds(queryTimeout));
            bind(statement, params);
            return statement;
        } catch (SQLException | RuntimeException e) {
            statement.close();
            throw e;
        }
    }

    Duration queryTimeout() {
        return queryTimeout;
    }

    int maxRows() {
        return maxRows;
    }

    static void bind(PreparedStatement statement, Object[] params) throws SQLException {
        if (params == null) {
            return;
        }
        for (int i = 0; i < params.length; i++) {
            bind(statement, i + 1, params[i]);
        }
    }

    static void bind(PreparedStatement statement, int index, Object value) throws SQLException {
        if (value instanceof java.time.LocalDate d) {
            statement.setObject(index, java.sql.Date.valueOf(d));
        } else if (value instanceof java.time.LocalDateTime t) {
            statement.setObject(index, java.sql.Timestamp.valueOf(t));
        } else if (value instanceof Enum<?> e) {
            statement.setString(index, e.name());
        } else {
            statement.setObject(index, value);
        }
    }

    static QueryResult read(ResultSet rs, int maxRows) throws SQLException {
        ResultSetMetaData meta = rs.getMetaData();
        int count = meta.getColumnCount();
        List<String> columns = new ArrayList<>(count);
        for (int i = 1; i <= count; i++) {
            columns.add(meta.getColumnLabel(i));
        }
        List<Row> rows = new ArrayList<>();
        boolean truncated = false;
        while (rs.next()) {
            if (rows.size() >= maxRows) {
                truncated = true;
                break;
            }
            Map<String, Object> values = new LinkedHashMap<>();
            for (int i = 1; i <= count; i++) {
                values.put(columns.get(i - 1), normalise(rs.getObject(i)));
            }
            rows.add(new Row(values));
        }
        if (truncated) {
            LoggerUtil.warning("Query result truncated at " + maxRows + " rows; use withMaxRows to read more");
        }
        return new QueryResult(columns, rows, truncated);
    }

    /** Reads LOBs into plain values so rows stay valid after the connection closes. */
    private static Object normalise(Object value) throws SQLException {
        if (value instanceof java.sql.Clob clob) {
            return clob.getSubString(1, (int) Math.min(clob.length(), Integer.MAX_VALUE));
        }
        if (value instanceof java.sql.Blob blob) {
            return blob.getBytes(1, (int) Math.min(blob.length(), Integer.MAX_VALUE));
        }
        return value;
    }

    static int seconds(Duration duration) {
        return (int) Math.max(1, Math.min(Integer.MAX_VALUE, duration.toSeconds()));
    }

    static String describe(String sql, Object[] params) {
        String oneLine = sql.replaceAll("\\s+", " ").trim();
        int count = params == null ? 0 : params.length;
        return oneLine + (count == 0 ? "" : " [" + count + " parameter(s) bound]");
    }

    static String loadSql(String classpathResource) {
        String path = classpathResource.startsWith("/") ? classpathResource.substring(1) : classpathResource;
        if (path.contains("..")) {
            throw new IllegalArgumentException("SQL resource path must not contain '..': " + classpathResource);
        }
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        try (InputStream in = (loader != null ? loader : Database.class.getClassLoader()).getResourceAsStream(path)) {
            if (in == null) {
                throw new IllegalArgumentException("SQL file not found on the classpath: " + classpathResource);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new DatabaseException("Could not read SQL file " + classpathResource, e);
        }
    }
}
