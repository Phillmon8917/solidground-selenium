# db: JDBC queries, procedures and transactions

```java
Database db = Database.fromEnv("APP_DB");        // APP_DB_URL, APP_DB_USER, APP_DB_PASSWORD

db.query("select * from orders where customer_id = ? and status = ?", 42, "PAID")
  .then().hasRowCount(1).column("total", Matchers.greaterThan(0));

db.queryFile("sql/open-orders.sql", customerId);                    // SQL kept in src/test/resources

ProcedureResult r = db.call("billing.close_month").in(2026).in(12).out(JDBCType.INTEGER).execute();
int closed = ((Number) r.out(3)).intValue();

db.rollbackAfter(tx -> {                                              // nothing written here survives
    tx.update("insert into customers(name) values (?)", "Test User");
    page.searchCustomer("Test User");
});

db.await("select status from payments where order_id = ?", orderId)
  .atMost(Duration.ofSeconds(20))
  .until(res -> "SETTLED".equals(res.single().getString("status")));
```

Values are always bound as parameters. Statements time out after 30 s and queries stop after 10,000 rows; change
this with `withQueryTimeout` and `withMaxRows`. Logs show the SQL and how many parameters were bound, never their
values. For parallel suites, pass a pooled `DataSource` to `Database.of(...)`.
