package io.github.phillmon.selenium.db;

import io.github.phillmon.selenium.utils.logging.LoggerUtil;

import java.sql.CallableStatement;
import java.sql.JDBCType;
import java.sql.ResultSet;
import java.sql.SQLType;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Builds and runs a stored procedure or function call, with input,
 * output and in-out parameters, and reads every result set it returns.
 *
 * <pre>{@code
 * ProcedureResult r = db.call("billing.close_month")
 *     .in(2026).in(12)
 *     .out(JDBCType.INTEGER)          // parameter 3
 *     .execute();
 * int closed = ((Number) r.out(3)).intValue();
 *
 * Object total = db.call("order_total").returns(JDBCType.DECIMAL).in(orderId).execute().returnValue();
 * }</pre>
 *
 * <p>The procedure name must be a plain or schema-qualified identifier.
 * It is checked before use, because names cannot be sent as bound
 * parameters; values always are.</p>
 */
public final class ProcedureCall {
    private static final Pattern NAME = Pattern.compile(
            "[A-Za-z_][A-Za-z0-9_$#]*(\\.[A-Za-z_][A-Za-z0-9_$#]*){0,2}");

    private final Database database;
    private final String name;
    private final List<Param> params = new ArrayList<>();
    private SQLType returnType;

    ProcedureCall(Database database, String name) {
        if (name == null || !NAME.matcher(name).matches()) {
            throw new IllegalArgumentException("Invalid procedure name '" + name
                    + "': use letters, digits, _ $ # and up to two dots, such as schema.procedure");
        }
        this.database = database;
        this.name = name;
    }

    /** Adds an input parameter. */
    public ProcedureCall in(Object value) {
        params.add(new Param(value, null, true));
        return this;
    }

    /** Adds an output parameter of the given SQL type. */
    public ProcedureCall out(SQLType type) {
        params.add(new Param(null, type, false));
        return this;
    }

    /** Adds a parameter that is both sent and read back. */
    public ProcedureCall inOut(Object value, SQLType type) {
        params.add(new Param(value, type, true));
        return this;
    }

    /** Calls a function and reads its return value, which comes before the other parameters. */
    public ProcedureCall returns(SQLType type) {
        this.returnType = type;
        return this;
    }

    /** @return the JDBC escape syntax this call will run */
    public String sql() {
        StringBuilder placeholders = new StringBuilder();
        for (int i = 0; i < params.size(); i++) {
            placeholders.append(i == 0 ? "?" : ", ?");
        }
        return (returnType != null ? "{? = call " : "{call ") + name + "(" + placeholders + ")}";
    }

    /** Runs the call. */
    public ProcedureResult execute() {
        String sql = sql();
        return database.withConnection(connection -> {
            try (CallableStatement statement = connection.prepareCall(sql)) {
                statement.setQueryTimeout(Database.seconds(database.queryTimeout()));
                int offset = returnType != null ? 1 : 0;
                if (returnType != null) {
                    statement.registerOutParameter(1, returnType);
                }
                for (int i = 0; i < params.size(); i++) {
                    Param p = params.get(i);
                    int index = i + 1 + offset;
                    if (p.input) {
                        Database.bind(statement, index, p.value);
                    }
                    if (p.outType != null) {
                        statement.registerOutParameter(index, p.outType);
                    }
                }

                List<QueryResult> resultSets = new ArrayList<>();
                List<Integer> updateCounts = new ArrayList<>();
                boolean isResultSet = statement.execute();
                while (true) {
                    if (isResultSet) {
                        try (ResultSet rs = statement.getResultSet()) {
                            resultSets.add(Database.read(rs, database.maxRows()));
                        }
                    } else {
                        int count = statement.getUpdateCount();
                        if (count == -1) {
                            break;
                        }
                        updateCounts.add(count);
                    }
                    isResultSet = statement.getMoreResults();
                }

                Object returnValue = returnType != null ? statement.getObject(1) : null;
                List<Object> outs = new ArrayList<>(Collections.nCopies(params.size(), null));
                for (int i = 0; i < params.size(); i++) {
                    if (params.get(i).outType != null) {
                        outs.set(i, statement.getObject(i + 1 + offset));
                    }
                }
                LoggerUtil.info("Called " + name + " with " + params.size() + " parameter(s): "
                        + resultSets.size() + " result set(s), " + updateCounts.size() + " update count(s)");
                return new ProcedureResult(returnValue, outs, resultSets, updateCounts);
            }
        });
    }

    private record Param(Object value, SQLType outType, boolean input) {
    }

    /** Convenience for {@code JDBCType.valueOf(name)}. */
    public static SQLType type(String jdbcTypeName) {
        return JDBCType.valueOf(jdbcTypeName);
    }
}
