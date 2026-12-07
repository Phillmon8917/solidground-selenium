package io.github.phillmon.selenium.db;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * One row of a query result. Column names are matched case-insensitively,
 * because databases disagree on whether {@code order_id} comes back as
 * ORDER_ID or order_id. Values are already read from the database, so a
 * Row stays usable after the connection is closed.
 */
public final class Row {
    private final Map<String, Object> values;
    private final Map<String, String> keys;

    Row(Map<String, Object> values) {
        this.values = Collections.unmodifiableMap(new LinkedHashMap<>(values));
        Map<String, String> index = new LinkedHashMap<>();
        values.keySet().forEach(k -> index.putIfAbsent(k.toLowerCase(Locale.ROOT), k));
        this.keys = index;
    }

    /** @return the column values in column order, keyed by the names the database returned */
    public Map<String, Object> asMap() {
        return values;
    }

    /** @return whether the row has the column */
    public boolean has(String column) {
        return keys.containsKey(column.toLowerCase(Locale.ROOT));
    }

    /**
     * @param column the column name, any case
     * @return the raw value, possibly null
     * @throws IllegalArgumentException if there is no such column
     */
    public Object get(String column) {
        String key = keys.get(column.toLowerCase(Locale.ROOT));
        if (key == null) {
            throw new IllegalArgumentException("No column '" + column + "'. Columns: " + values.keySet());
        }
        return values.get(key);
    }

    public Optional<Object> find(String column) {
        return has(column) ? Optional.ofNullable(get(column)) : Optional.empty();
    }

    public String getString(String column) {
        Object v = get(column);
        return v == null ? null : v.toString();
    }

    public Integer getInt(String column) {
        Object v = get(column);
        return v == null ? null : v instanceof Number n ? n.intValue() : Integer.valueOf(v.toString().trim());
    }

    public Long getLong(String column) {
        Object v = get(column);
        return v == null ? null : v instanceof Number n ? n.longValue() : Long.valueOf(v.toString().trim());
    }

    public BigDecimal getBigDecimal(String column) {
        Object v = get(column);
        if (v == null) return null;
        if (v instanceof BigDecimal b) return b;
        if (v instanceof Number n) return new BigDecimal(n.toString());
        return new BigDecimal(v.toString().trim());
    }

    public Boolean getBoolean(String column) {
        Object v = get(column);
        if (v == null) return null;
        if (v instanceof Boolean b) return b;
        if (v instanceof Number n) return n.intValue() != 0;
        String s = v.toString().trim().toLowerCase(Locale.ROOT);
        return s.equals("true") || s.equals("y") || s.equals("yes") || s.equals("1");
    }

    public LocalDateTime getDateTime(String column) {
        Object v = get(column);
        if (v == null) return null;
        if (v instanceof LocalDateTime t) return t;
        if (v instanceof java.sql.Timestamp t) return t.toLocalDateTime();
        if (v instanceof java.time.OffsetDateTime t) return t.toLocalDateTime();
        if (v instanceof java.sql.Date d) return d.toLocalDate().atStartOfDay();
        return LocalDateTime.parse(v.toString().trim().replace(' ', 'T'));
    }

    public LocalDate getDate(String column) {
        Object v = get(column);
        if (v == null) return null;
        if (v instanceof LocalDate d) return d;
        if (v instanceof java.sql.Date d) return d.toLocalDate();
        return getDateTime(column).toLocalDate();
    }

    @Override
    public String toString() {
        return values.toString();
    }
}
