package io.github.phillmon.selenium.modulars.network;

import io.github.phillmon.selenium.modulars.network.capture.CapturedExchange;
import io.github.phillmon.selenium.modulars.network.capture.NetworkCapture;
import io.github.phillmon.selenium.modulars.network.capture.NetworkCaptures;
import io.github.phillmon.selenium.utils.logging.LoggerUtil;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.support.ui.FluentWait;
import org.openqa.selenium.support.ui.Wait;

import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Watches the browser's real network traffic and checks that expected
 * requests happened with the expected status codes and, optionally,
 * response bodies. Works in Chrome, Edge, Firefox and Safari, locally or
 * on a Selenium Grid: {@link NetworkCaptures} picks Chrome DevTools,
 * WebDriver BiDi or the in-page recorder depending on what the browser
 * supports.
 *
 * <p>Response bodies are not written to logs or reports unless
 * {@code solidground.network.logBodies=true} is set, because API
 * responses often carry tokens and personal data.</p>
 */
class NetworkResponseValidator {

    private static final List<Integer> DEFAULT_SUCCESS = List.of(200, 201, 204);
    private static final Duration POLL_INTERVAL = Duration.ofMillis(300);

    private final WebDriver driver;
    private final NetworkCapture capture;

    NetworkResponseValidator(WebDriver driver) {
        this(driver, NetworkCaptures.open(driver));
    }

    NetworkResponseValidator(WebDriver driver, NetworkCapture capture) {
        if (driver == null) {
            throw new NetworkResponseValidationException("driver must not be null");
        }
        this.driver = driver;
        this.capture = capture;
    }

    void validateActionsAndResponses(List<Runnable> actions, List<ResponseExpectation> expectations, Duration timeout) {
        capture.clear();

        LoggerUtil.info("Running " + actions.size() + " action(s), validating "
                + expectations.size() + " response(s) within " + timeout + " [" + capture.name() + "]");

        actions.forEach(Runnable::run);

        Set<String> claimedIds = new HashSet<>();
        for (ResponseExpectation expectation : expectations) {
            CapturedExchange match = awaitMatch(expectation, timeout, claimedIds, "response: " + expectation);
            claimedIds.add(match.getId());
            validate(match, expectation);
            LoggerUtil.info("Validated response: " + expectation);
        }
    }

    void validateSubmitAndFetch(List<Runnable> actions, ResponseExpectation submit,
                                ResponseExpectation fetch, Duration timeout,
                                Duration fetchRetryDelay, Duration reloadTimeout) {
        capture.clear();

        LoggerUtil.info("Running " + actions.size() + " action(s); validating submit="
                + submit + ", fetch=" + fetch + " [" + capture.name() + "]");

        actions.forEach(Runnable::run);

        Set<String> claimedIds = new HashSet<>();

        CapturedExchange submitMatch = awaitMatch(submit, timeout, claimedIds, "submit response: " + submit);
        claimedIds.add(submitMatch.getId());
        validate(submitMatch, submit);
        LoggerUtil.info("Validated submit response: " + submit);

        CapturedExchange fetchMatch;
        try {
            fetchMatch = awaitMatch(fetch, fetchRetryDelay, claimedIds, "fetch response: " + fetch);
        } catch (NetworkResponseValidationException initialTimeout) {
            LoggerUtil.warning("Fetch response not found within " + fetchRetryDelay
                    + " for " + fetch + "; refreshing and retrying");
            driver.navigate().refresh();
            fetchMatch = awaitMatch(fetch, reloadTimeout, claimedIds, "fetch response after refresh: " + fetch);
        }
        claimedIds.add(fetchMatch.getId());
        validate(fetchMatch, fetch);
        LoggerUtil.info("Validated fetch response: " + fetch);
    }

    private CapturedExchange awaitMatch(ResponseExpectation expectation, Duration timeout,
                                        Set<String> claimedIds, String description) {
        CapturedExchange[] holder = new CapturedExchange[1];
        try {
            newWait(timeout).until(d -> {
                holder[0] = locateMatch(expectation, claimedIds);
                return holder[0] != null;
            });
            return holder[0];
        } catch (org.openqa.selenium.TimeoutException te) {
            logNetworkState("Timed out waiting for " + description);
            throw new NetworkResponseValidationException(
                    "Timed out after " + timeout + " waiting for " + description, te);
        }
    }

    private Wait<WebDriver> newWait(Duration timeout) {
        return new FluentWait<>(driver)
                .withTimeout(timeout)
                .pollingEvery(POLL_INTERVAL)
                // a page mid-navigation can reject the capture's reads; keep polling
                .ignoring(RuntimeException.class);
    }

    private CapturedExchange locateMatch(ResponseExpectation expectation, Set<String> claimedIds) {
        for (CapturedExchange exchange : capture.exchanges()) {
            if (!claimedIds.contains(exchange.getId()) && exchange.getStatus() != 0 && matches(exchange, expectation)) {
                return exchange;
            }
        }
        return null;
    }

    static boolean matches(CapturedExchange exchange, ResponseExpectation e) {
        boolean urlMatch = exchange.getUrl().contains(e.getUrl());
        boolean methodMatch = e.getMethod() == null || exchange.getMethod().equalsIgnoreCase(e.getMethod());
        boolean statusMatch = e.getStatus() == null || exchange.getStatus() == e.getStatus();
        return urlMatch && methodMatch && statusMatch;
    }

    private void validate(CapturedExchange exchange, ResponseExpectation expectation) {
        List<Integer> allowed = expectation.getExpectedStatuses() != null
                ? expectation.getExpectedStatuses()
                : (expectation.getStatus() != null ? List.of(expectation.getStatus()) : DEFAULT_SUCCESS);

        if (!allowed.contains(exchange.getStatus())) {
            String message = "Unexpected status " + exchange.getStatus() + " for " + expectation
                    + " (expected one of: " + allowed + ")";
            LoggerUtil.error(message);
            throw new NetworkResponseValidationException(message);
        }

        if (expectation.hasBodyValidator()) {
            Optional<String> body = awaitBody(exchange);
            if (body.isEmpty()) {
                String message = "Could not read the response body for " + expectation + " using the "
                        + capture.name() + " capture. Bodies of page navigations need Chrome or Edge; "
                        + "in Firefox and Safari only fetch and XMLHttpRequest bodies can be read.";
                LoggerUtil.error(message);
                throw new NetworkResponseValidationException(message);
            }
            if (!expectation.getBodyValidator().test(body.get())) {
                String message = "Response body validation failed for " + expectation + describeBody(body.get());
                LoggerUtil.error(message);
                throw new NetworkResponseValidationException(message);
            }
        }
    }

    /** Gives the in-page recorder a moment, since it stores bodies after the response object resolves. */
    private Optional<String> awaitBody(CapturedExchange exchange) {
        long deadline = System.nanoTime() + Duration.ofSeconds(2).toNanos();
        Optional<String> body = capture.body(exchange);
        while (body.isEmpty() && System.nanoTime() < deadline) {
            try {
                Thread.sleep(100);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
            body = capture.body(exchange);
        }
        return body;
    }

    static String describeBody(String body) {
        if (!Boolean.parseBoolean(System.getProperty("solidground.network.logBodies", "false"))) {
            return " (body hidden; set -Dsolidground.network.logBodies=true to include it)";
        }
        String text = body == null ? "" : body;
        return "\nBody: " + (text.length() > 500 ? text.substring(0, 500) + "...[truncated]" : text);
    }

    void logNetworkState(String context) {
        List<CapturedExchange> exchanges = capture.exchanges();
        if (exchanges.isEmpty()) {
            LoggerUtil.info(context + " - no network responses captured [" + capture.name() + "]");
            return;
        }
        LoggerUtil.info(context + " - captured " + exchanges.size() + " response(s) [" + capture.name() + "]:");
        for (CapturedExchange exchange : exchanges) {
            LoggerUtil.info("  [" + exchange.getId() + "] " + exchange.getMethod() + " "
                    + stripQuery(exchange.getUrl()) + " -> " + exchange.getStatus());
        }
    }

    /** Hides query strings, which often carry tokens, before urls reach logs. */
    static String stripQuery(String url) {
        int cut = url.indexOf('?');
        return cut >= 0 ? url.substring(0, cut) + "?[redacted]" : url;
    }

    void clear() {
        capture.clear();
    }

    void close() {
        LoggerUtil.info("Closing " + capture.name() + " network capture");
        capture.close();
    }
}
