package io.github.phillmon.selenium.assertions;

import io.github.phillmon.selenium.utils.logging.LoggerUtil;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;

/**
 * Fluent assertions for any value, with readable failure messages and a
 * soft mode that collects every failure before failing once.
 *
 * <pre>{@code
 * Expect.that("order total", total).isGreaterThan(0).matches(Matchers.lessThan(10_000));
 *
 * Expect.Soft soft = Expect.soft();
 * soft.that("status", status).isEqualTo("PAID");
 * soft.that("items", items).matches(Matchers.hasSize(3));
 * soft.assertAll();
 * }</pre>
 */
public final class Expect {
    private Expect() {
    }

    /** Starts a hard assertion, which fails at the first broken check. */
    public static <T> Value<T> that(T actual) {
        return new Value<>("value", actual, Expect::fail);
    }

    /** Starts a hard assertion with a name used in failure messages. */
    public static <T> Value<T> that(String description, T actual) {
        return new Value<>(description, actual, Expect::fail);
    }

    /** Starts a group of soft assertions; call {@link Soft#assertAll()} at the end. */
    public static Soft soft() {
        return new Soft();
    }

    private static void fail(AssertionError error) {
        LoggerUtil.error(error.getMessage());
        throw error;
    }

    /** Collects failures instead of throwing, then reports all of them at once. */
    public static final class Soft {
        private final List<AssertionError> failures = Collections.synchronizedList(new ArrayList<>());

        private Soft() {
        }

        public <T> Value<T> that(T actual) {
            return new Value<>("value", actual, failures::add);
        }

        public <T> Value<T> that(String description, T actual) {
            return new Value<>(description, actual, failures::add);
        }

        /** @return the failures collected so far */
        public List<AssertionError> failures() {
            return List.copyOf(failures);
        }

        /** Fails with every collected failure listed, if there were any. */
        public void assertAll() {
            if (failures.isEmpty()) {
                return;
            }
            StringBuilder message = new StringBuilder(failures.size() + " assertion(s) failed:");
            for (int i = 0; i < failures.size(); i++) {
                message.append("\n  ").append(i + 1).append(". ").append(failures.get(i).getMessage());
            }
            AssertionError combined = new AssertionError(message.toString());
            failures.forEach(combined::addSuppressed);
            failures.clear();
            Expect.fail(combined);
        }
    }

    /**
     * Checks on one value. Every method returns this object, so checks
     * chain; a hard assertion stops at the first failure, a soft one
     * records it and continues.
     *
     * @param <T> the value's type
     */
    public static final class Value<T> {
        private final String description;
        private final T actual;
        private final java.util.function.Consumer<AssertionError> onFailure;

        Value(String description, T actual, java.util.function.Consumer<AssertionError> onFailure) {
            this.description = description;
            this.actual = actual;
            this.onFailure = onFailure;
        }

        /** @return the value under test */
        public T actual() {
            return actual;
        }

        public Value<T> matches(Matcher<? super T> matcher) {
            if (!matcher.matches(actual)) {
                onFailure.accept(new AssertionError("Expected " + description + " to be " + matcher.describe()
                        + " but was " + Matchers.show(actual)));
            }
            return this;
        }

        public Value<T> satisfies(Predicate<? super T> check, String expectation) {
            return matches(Matchers.of(check, expectation));
        }

        public Value<T> isEqualTo(Object expected) {
            return matches(Matchers.equalTo(expected));
        }

        public Value<T> isNotEqualTo(Object unexpected) {
            return matches(Matchers.not(Matchers.equalTo(unexpected)));
        }

        public Value<T> isNull() {
            return matches(Matchers.nullValue());
        }

        public Value<T> isNotNull() {
            return matches(Matchers.notNullValue());
        }

        public Value<T> isTrue() {
            return matches(Matchers.of(Boolean.TRUE::equals, "true"));
        }

        public Value<T> isFalse() {
            return matches(Matchers.of(Boolean.FALSE::equals, "false"));
        }

        public Value<T> contains(String part) {
            return matches(Matchers.containsString(part));
        }

        public Value<T> isGreaterThan(Number bound) {
            return matches(Matchers.greaterThan(bound));
        }

        public Value<T> isLessThan(Number bound) {
            return matches(Matchers.lessThan(bound));
        }

        public Value<T> hasSize(int size) {
            return matches(Matchers.hasSize(size));
        }

        public Value<T> isEmpty() {
            return matches(Matchers.empty());
        }

        public Value<T> isOneOf(Object... values) {
            return matches(Matchers.oneOf(values));
        }

        public Value<T> isSameAs(Object other) {
            return matches(Matchers.of(a -> a == other, "the same instance as " + Objects.toString(other)));
        }
    }
}
