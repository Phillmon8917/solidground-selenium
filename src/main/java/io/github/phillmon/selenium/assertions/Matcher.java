package io.github.phillmon.selenium.assertions;

/**
 * A reusable check on a value, with a readable description for failure
 * messages. Build them with {@link Matchers}; they are shared by the
 * REST, JDBC and general assertion APIs.
 *
 * @param <T> the type of value checked
 */
public interface Matcher<T> {

    /**
     * @param actual the value to check, possibly null
     * @return whether the value passes
     */
    boolean matches(T actual);

    /** @return what a passing value looks like, such as "a string containing 'abc'" */
    String describe();
}
