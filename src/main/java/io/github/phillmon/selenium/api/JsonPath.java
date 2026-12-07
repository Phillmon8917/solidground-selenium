package io.github.phillmon.selenium.api;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Reads values out of parsed JSON (maps, lists and plain values) with a
 * small dotted path language:
 * <ul>
 *   <li>{@code user.name} - a field of a field</li>
 *   <li>{@code items[0].id}, {@code items[-1]} - list items, negative counts from the end</li>
 *   <li>{@code items.id} - the field of every item, as a list</li>
 *   <li>{@code items.size()} - the size of a list, map or string</li>
 *   <li>{@code $} or an empty path - the whole document; a leading {@code $.} is allowed</li>
 * </ul>
 */
public final class JsonPath {
    private JsonPath() {
    }

    /**
     * @param document parsed JSON
     * @param path     the path to read
     * @return the value, or null if any step is missing
     */
    public static Object read(Object document, String path) {
        if (path == null || path.isBlank() || path.equals("$")) {
            return document;
        }
        String p = path.startsWith("$.") ? path.substring(2) : path;
        Object current = document;
        for (String segment : split(p)) {
            if (current == null) {
                return null;
            }
            current = step(current, segment);
        }
        return current;
    }

    private static Object step(Object current, String segment) {
        if (segment.equals("size()")) {
            if (current instanceof List<?> l) return l.size();
            if (current instanceof Map<?, ?> m) return m.size();
            if (current instanceof CharSequence s) return s.length();
            return null;
        }
        String name = segment;
        List<Integer> indexes = new ArrayList<>();
        int bracket = segment.indexOf('[');
        if (bracket >= 0) {
            name = segment.substring(0, bracket);
            String rest = segment.substring(bracket);
            while (rest.startsWith("[")) {
                int close = rest.indexOf(']');
                if (close < 0) {
                    throw new IllegalArgumentException("Unclosed [ in path segment '" + segment + "'");
                }
                indexes.add(Integer.parseInt(rest.substring(1, close).trim()));
                rest = rest.substring(close + 1);
            }
            if (!rest.isEmpty()) {
                throw new IllegalArgumentException("Unexpected text after ] in path segment '" + segment + "'");
            }
        }
        Object value = name.isEmpty() ? current : field(current, name);
        for (int index : indexes) {
            if (!(value instanceof List<?> list)) {
                return null;
            }
            int i = index < 0 ? list.size() + index : index;
            if (i < 0 || i >= list.size()) {
                return null;
            }
            value = list.get(i);
        }
        return value;
    }

    private static Object field(Object current, String name) {
        if (current instanceof Map<?, ?> map) {
            return map.get(name);
        }
        if (current instanceof List<?> list) {
            List<Object> collected = new ArrayList<>(list.size());
            for (Object item : list) {
                collected.add(item instanceof Map<?, ?> m ? m.get(name) : null);
            }
            return collected;
        }
        return null;
    }

    private static List<String> split(String path) {
        List<String> parts = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        int depth = 0;
        for (char c : path.toCharArray()) {
            if (c == '[') depth++;
            if (c == ']') depth--;
            if (c == '.' && depth == 0) {
                if (current.length() > 0) {
                    parts.add(current.toString());
                }
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        if (current.length() > 0) {
            parts.add(current.toString());
        }
        return parts;
    }
}
