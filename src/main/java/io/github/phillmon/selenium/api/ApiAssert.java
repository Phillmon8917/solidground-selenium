package io.github.phillmon.selenium.api;

import io.github.phillmon.selenium.assertions.Expect;
import io.github.phillmon.selenium.assertions.Matcher;
import io.github.phillmon.selenium.assertions.Matchers;

import java.time.Duration;
import java.util.function.Consumer;

/**
 * Fluent checks on an {@link ApiResponse}, in the given/when/then style.
 * Failure messages include the request and the status; the body is only
 * included when {@code solidground.api.logBodies=true}, since API bodies
 * often hold tokens and personal data.
 */
public final class ApiAssert {
    private final ApiResponse response;

    ApiAssert(ApiResponse response) {
        this.response = response;
    }

    public ApiAssert statusCode(int expected) {
        return statusCode(Matchers.equalTo(expected));
    }

    public ApiAssert statusCode(Matcher<Object> matcher) {
        check("status of " + response + bodyHint(), response.statusCode(), matcher);
        return this;
    }

    /** Checks for any 2xx status. */
    public ApiAssert isSuccessful() {
        return statusCode(Matchers.between(200, 299));
    }

    public ApiAssert header(String name, Matcher<Object> matcher) {
        check("header " + name + " of " + response, response.header(name).orElse(null), matcher);
        return this;
    }

    public ApiAssert header(String name, String expected) {
        return header(name, Matchers.equalTo(expected));
    }

    public ApiAssert contentType(String expectedPart) {
        return header("Content-Type", Matchers.containsStringIgnoringCase(expectedPart));
    }

    /** Checks the value at a {@link JsonPath} in the JSON body. */
    public ApiAssert body(String path, Matcher<Object> matcher) {
        check("JSON " + path + " of " + response + bodyHint(), response.path(path), matcher);
        return this;
    }

    /** Checks the whole body as text. */
    public ApiAssert body(Matcher<Object> matcher) {
        check("body of " + response, response.body(), matcher);
        return this;
    }

    /** Checks that the response arrived within the time limit. */
    public ApiAssert timeBelow(Duration limit) {
        check("time of " + response, response.time().toMillis(), Matchers.lessThan(limit.toMillis()));
        return this;
    }

    /** Runs any custom check on the response. */
    public ApiAssert satisfies(Consumer<ApiResponse> check) {
        check.accept(response);
        return this;
    }

    /** @return this, for readability: {@code .then().statusCode(200).and().body(...)} */
    public ApiAssert and() {
        return this;
    }

    /** @return the response, to read values from it */
    public ApiResponse extract() {
        return response;
    }

    private static void check(String description, Object actual, Matcher<Object> matcher) {
        Expect.that(description, actual).matches(matcher);
    }

    private String bodyHint() {
        if (!Boolean.parseBoolean(System.getProperty("solidground.api.logBodies", "false"))) {
            return "";
        }
        String body = response.body();
        return " (body: " + (body.length() > 500 ? body.substring(0, 500) + "...[truncated]" : body) + ")";
    }
}
