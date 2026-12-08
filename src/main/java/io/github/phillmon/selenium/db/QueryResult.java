package io.github.phillmon.selenium.db;

import io.github.phillmon.selenium.assertions.Expect;
import io.github.phillmon.selenium.assertions.Matcher;
import io.github.phillmon.selenium.assertions.Matchers;

import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * The rows a query returned, fully read into memory so it can be checked
 * after the connection is closed. Fluent checks are available through
 * {@link #then()}.
 *
 * <pre>{@code
 * db.query("select status, total from orders where id = ?", orderId)
 *   .then()
 *   .hasRowCount(1)
 *   .column("status", Matchers.equalTo("PAID"))
 *   .column("total", Matchers.greaterThan(0));
 * }</pre>
 */
public final class QueryResult implements Iterable<Row> {
    private final List<String> columns;
    private final List<Row> rows;
    private final boolean truncated;

    QueryResult(List<String> columns, List<Row> rows, boolean truncated) {
        this.columns = List.copyOf(columns);
        this.rows = List.copyOf(rows);
        this.truncated = truncated;
    }

    /** @return the column names, in order */
    public List<String> columns() {
        return columns;
    }

    /** @return every row */
    public List<Row> rows() {
        return rows;
    }

    /** @return how many rows were read */
    public int rowCount() {
        return rows.size();
    }

    /** @return whether the database had more rows than the max-rows limit allowed through */
    public boolean isTruncated() {
        return truncated;
    }

    public boolean isEmpty() {
        return rows.isEmpty();
    }

    /** @return the first row, if any */
    public Optional<Row> first() {
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }

    /**
     * @return the only row
     * @throws AssertionError unless there is exactly one row
     */
    public Row single() {
        if (rows.size() != 1) {
            throw new AssertionError("Expected exactly one row but got " + rows.size());
        }
        return rows.get(0);
    }

    /** @return the row at the index */
    public Row row(int index) {
        return rows.get(index);
    }

    /** @return the value of one column for every row */
    public List<Object> column(String column) {
        return rows.stream().map(r -> r.get(column)).toList();
    }

    /** @return the first column of the first row, for queries like select count(*) */
    public Object scalar() {
        Row row = single();
        return row.asMap().values().iterator().next();
    }

    /** @return the rows that pass the filter */
    public List<Row> where(Predicate<Row> filter) {
        return rows.stream().filter(filter).toList();
    }

    @Override
    public Iterator<Row> iterator() {
        return rows.iterator();
    }

    /** @return fluent checks on this result */
    public Assert then() {
        return new Assert(this);
    }

    @Override
    public String toString() {
        return rowCount() + " row(s) " + columns + (truncated ? " (truncated)" : "");
    }

    /** Fluent checks on a {@link QueryResult}. Each fails with the actual rows in the message. */
    public static final class Assert {
        private final QueryResult result;

        Assert(QueryResult result) {
            this.result = result;
        }

        public Assert hasRowCount(int expected) {
            Expect.that("row count of " + result, result.rowCount()).isEqualTo(expected);
            return this;
        }

        public Assert isEmpty() {
            return hasRowCount(0);
        }

        public Assert isNotEmpty() {
            Expect.that("row count of " + result, result.rowCount()).isGreaterThan(0);
            return this;
        }

        public Assert hasColumns(String... names) {
            for (String name : names) {
                Expect.that("columns", result.columns).satisfies(
                        cols -> cols.stream().anyMatch(c -> c.equalsIgnoreCase(name)), "including " + name);
            }
            return this;
        }

        /** Checks a column of the first row. */
        public Assert column(String column, Matcher<Object> matcher) {
            Row first = result.first().orElseThrow(() -> new AssertionError("No rows to check column " + column));
            Expect.that(column, first.get(column)).matches(matcher);
            return this;
        }

        /** Checks a column of the row at the index. */
        public Assert column(int row, String column, Matcher<Object> matcher) {
            Expect.that("row " + row + " " + column, result.row(row).get(column)).matches(matcher);
            return this;
        }

        /** Checks that some row has the column equal to the value. */
        public Assert containsRowWith(String column, Object value) {
            boolean found = result.rows.stream().anyMatch(r -> Matchers.equalTo(value).matches(r.get(column)));
            if (!found) {
                throw new AssertionError("No row with " + column + " = " + value + ". Values: " + result.column(column));
            }
            return this;
        }

        /** Checks every row against a condition. */
        public Assert everyRow(Predicate<Row> condition, String description) {
            for (int i = 0; i < result.rowCount(); i++) {
                if (!condition.test(result.row(i))) {
                    throw new AssertionError("Row " + i + " is not " + description + ": " + result.row(i));
                }
            }
            return this;
        }

        /** @return the result, to keep working with it */
        public QueryResult and() {
            return result;
        }
    }
}
