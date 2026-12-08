package io.github.phillmon.selenium.assertions;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collection;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * Ready-made {@link Matcher}s, in the style of Hamcrest but with no extra
 * dependency. Numbers compare by value, so {@code equalTo(5)} matches a
 * JSON 5, a Long 5 or a BigDecimal 5.0.
 */
public final class Matchers {
    private Matchers() {
    }

    public static <T> Matcher<T> equalTo(Object expected) {
        return of(actual -> valueEquals(actual, expected), "equal to " + show(expected));
    }

    public static <T> Matcher<T> not(Matcher<T> matcher) {
        return of(actual -> !matcher.matches(actual), "not " + matcher.describe());
    }

    public static <T> Matcher<T> notNullValue() {
        return of(Objects::nonNull, "not null");
    }

    public static <T> Matcher<T> nullValue() {
        return of(Objects::isNull, "null");
    }

    public static <T> Matcher<T> containsString(String part) {
        return of(actual -> actual != null && actual.toString().contains(part), "a string containing " + show(part));
    }

    public static <T> Matcher<T> containsStringIgnoringCase(String part) {
        return of(actual -> actual != null && actual.toString().toLowerCase(java.util.Locale.ROOT)
                .contains(part.toLowerCase(java.util.Locale.ROOT)), "a string containing " + show(part) + " ignoring case");
    }

    public static <T> Matcher<T> startsWith(String prefix) {
        return of(actual -> actual != null && actual.toString().startsWith(prefix), "a string starting with " + show(prefix));
    }

    public static <T> Matcher<T> endsWith(String suffix) {
        return of(actual -> actual != null && actual.toString().endsWith(suffix), "a string ending with " + show(suffix));
    }

    public static <T> Matcher<T> matchesPattern(String regex) {
        Pattern pattern = Pattern.compile(regex);
        return of(actual -> actual != null && pattern.matcher(actual.toString()).matches(), "a string matching /" + regex + "/");
    }

    public static <T> Matcher<T> blankOrNull() {
        return of(actual -> actual == null || actual.toString().isBlank(), "blank or null");
    }

    public static <T> Matcher<T> hasSize(int size) {
        return of(actual -> sizeOf(actual) == size, "a collection, map, array or string of size " + size);
    }

    public static <T> Matcher<T> empty() {
        return hasSize(0);
    }

    public static <T> Matcher<T> hasItem(Object item) {
        return of(actual -> actual instanceof Collection<?> c && c.stream().anyMatch(e -> valueEquals(e, item)),
                "a collection containing " + show(item));
    }

    public static <T> Matcher<T> hasItems(Object... items) {
        return of(actual -> actual instanceof Collection<?> c
                        && Arrays.stream(items).allMatch(item -> c.stream().anyMatch(e -> valueEquals(e, item))),
                "a collection containing all of " + show(Arrays.asList(items)));
    }

    public static <T> Matcher<T> everyItem(Matcher<Object> matcher) {
        return of(actual -> actual instanceof Collection<?> c && c.stream().allMatch(matcher::matches),
                "a collection where every item is " + matcher.describe());
    }

    public static <T> Matcher<T> hasKey(String key) {
        return of(actual -> actual instanceof Map<?, ?> m && m.containsKey(key), "a map with key " + show(key));
    }

    public static <T> Matcher<T> oneOf(Object... values) {
        return of(actual -> Arrays.stream(values).anyMatch(v -> valueEquals(actual, v)), "one of " + show(Arrays.asList(values)));
    }

    public static <T> Matcher<T> greaterThan(Number bound) {
        return of(actual -> compare(actual, bound) > 0, "greater than " + bound);
    }

    public static <T> Matcher<T> greaterThanOrEqualTo(Number bound) {
        return of(actual -> compare(actual, bound) >= 0, "at least " + bound);
    }

    public static <T> Matcher<T> lessThan(Number bound) {
        return of(actual -> compare(actual, bound) < 0, "less than " + bound);
    }

    public static <T> Matcher<T> lessThanOrEqualTo(Number bound) {
        return of(actual -> compare(actual, bound) <= 0, "at most " + bound);
    }

    public static <T> Matcher<T> between(Number low, Number high) {
        return of(actual -> compare(actual, low) >= 0 && compare(actual, high) <= 0, "between " + low + " and " + high);
    }

    public static <T> Matcher<T> closeTo(double expected, double delta) {
        return of(actual -> actual instanceof Number n && Math.abs(n.doubleValue() - expected) <= delta,
                "within " + delta + " of " + expected);
    }

    @SafeVarargs
    public static <T> Matcher<T> allOf(Matcher<? super T>... matchers) {
        return of(actual -> Arrays.stream(matchers).allMatch(m -> m.matches(actual)),
                String.join(" and ", Arrays.stream(matchers).map(Matcher::describe).toList()));
    }

    @SafeVarargs
    public static <T> Matcher<T> anyOf(Matcher<? super T>... matchers) {
        return of(actual -> Arrays.stream(matchers).anyMatch(m -> m.matches(actual)),
                String.join(" or ", Arrays.stream(matchers).map(Matcher::describe).toList()));
    }

    /** Wraps any predicate as a matcher with the given description. */
    public static <T> Matcher<T> of(Predicate<? super T> predicate, String description) {
        return new Matcher<>() {
            @Override
            public boolean matches(T actual) {
                try {
                    return predicate.test(actual);
                } catch (RuntimeException e) {
                    return false;
                }
            }

            @Override
            public String describe() {
                return description;
            }
        };
    }

    /** Equality that treats numbers by value and compares a String with a number's text. */
    static boolean valueEquals(Object actual, Object expected) {
        if (actual == null || expected == null) {
            return actual == expected;
        }
        if (actual instanceof Number a && expected instanceof Number e) {
            return toBigDecimal(a).compareTo(toBigDecimal(e)) == 0;
        }
        return actual.equals(expected);
    }

    static int compare(Object actual, Number bound) {
        if (!(actual instanceof Number n)) {
            throw new IllegalArgumentException("not a number: " + actual);
        }
        return toBigDecimal(n).compareTo(toBigDecimal(bound));
    }

    static BigDecimal toBigDecimal(Number n) {
        if (n instanceof BigDecimal b) {
            return b;
        }
        if (n instanceof Double || n instanceof Float) {
            return BigDecimal.valueOf(n.doubleValue());
        }
        if (n instanceof java.math.BigInteger bi) {
            return new BigDecimal(bi);
        }
        return BigDecimal.valueOf(n.longValue());
    }

    static int sizeOf(Object value) {
        if (value instanceof Collection<?> c) return c.size();
        if (value instanceof Map<?, ?> m) return m.size();
        if (value instanceof CharSequence s) return s.length();
        if (value != null && value.getClass().isArray()) return java.lang.reflect.Array.getLength(value);
        return -1;
    }

    static String show(Object value) {
        if (value instanceof CharSequence) {
            return "\"" + value + "\"";
        }
        return String.valueOf(value);
    }
}
