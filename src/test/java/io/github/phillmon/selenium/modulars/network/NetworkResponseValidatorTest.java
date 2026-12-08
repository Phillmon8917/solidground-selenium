package io.github.phillmon.selenium.modulars.network;

import io.github.phillmon.selenium.modulars.network.capture.CapturedExchange;
import io.github.phillmon.selenium.modulars.network.capture.NetworkCapture;
import org.openqa.selenium.WebDriver;
import org.testng.annotations.Test;

import java.lang.reflect.Proxy;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertFalse;
import static org.testng.Assert.assertThrows;
import static org.testng.Assert.assertTrue;

/** Checks the browser-independent matching logic with a fake capture and a stub driver. */
public class NetworkResponseValidatorTest {

    private static final class FakeCapture implements NetworkCapture {
        final List<CapturedExchange> exchanges = new CopyOnWriteArrayList<>();
        final Map<String, String> bodies = new ConcurrentHashMap<>();

        @Override public String name() { return "fake"; }
        @Override public List<CapturedExchange> exchanges() { return new ArrayList<>(exchanges); }
        @Override public Optional<String> body(CapturedExchange e) { return Optional.ofNullable(bodies.get(e.getId())); }
        @Override public boolean supportsBodies() { return true; }
        @Override public void clear() { exchanges.clear(); bodies.clear(); }
        @Override public void close() { }
    }

    private static WebDriver stubDriver() {
        return (WebDriver) Proxy.newProxyInstance(WebDriver.class.getClassLoader(), new Class<?>[]{WebDriver.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("toString")) return "stub";
                    if (method.getName().equals("hashCode")) return 1;
                    if (method.getName().equals("equals")) return proxy == args[0];
                    return null;
                });
    }

    @Test
    public void matchesUrlMethodAndStatus() {
        FakeCapture capture = new FakeCapture();
        NetworkResponseValidator validator = new NetworkResponseValidator(stubDriver(), capture);
        validator.validateActionsAndResponses(
                List.of(() -> capture.exchanges.add(new CapturedExchange("1", "https://app/api/orders?x=1", "POST", 201))),
                List.of(new ResponseExpectation("/api/orders", "POST", 201)),
                Duration.ofSeconds(2));
    }

    @Test
    public void failsOnUnexpectedStatus() {
        FakeCapture capture = new FakeCapture();
        NetworkResponseValidator validator = new NetworkResponseValidator(stubDriver(), capture);
        assertThrows(NetworkResponseValidationException.class, () -> validator.validateActionsAndResponses(
                List.of(() -> capture.exchanges.add(new CapturedExchange("1", "https://app/api/orders", "GET", 500))),
                List.of(new ResponseExpectation("/api/orders", "GET")),
                Duration.ofSeconds(2)));
    }

    @Test
    public void timesOutWhenNoResponseMatches() {
        FakeCapture capture = new FakeCapture();
        NetworkResponseValidator validator = new NetworkResponseValidator(stubDriver(), capture);
        assertThrows(NetworkResponseValidationException.class, () -> validator.validateActionsAndResponses(
                List.of(() -> { }), List.of(new ResponseExpectation("/never")), Duration.ofMillis(400)));
    }

    @Test
    public void eachResponseIsClaimedOnlyOnce() {
        FakeCapture capture = new FakeCapture();
        NetworkResponseValidator validator = new NetworkResponseValidator(stubDriver(), capture);
        assertThrows(NetworkResponseValidationException.class, () -> validator.validateActionsAndResponses(
                List.of(() -> capture.exchanges.add(new CapturedExchange("1", "https://app/api/a", "GET", 200))),
                List.of(new ResponseExpectation("/api/a"), new ResponseExpectation("/api/a")),
                Duration.ofMillis(400)));
    }

    @Test
    public void bodyValidatorRunsAndHidesBodyFromMessages() {
        FakeCapture capture = new FakeCapture();
        NetworkResponseValidator validator = new NetworkResponseValidator(stubDriver(), capture);
        NetworkResponseValidationException error = null;
        try {
            validator.validateActionsAndResponses(List.of(() -> {
                capture.exchanges.add(new CapturedExchange("1", "https://app/api/me", "GET", 200));
                capture.bodies.put("1", "{\"token\":\"top-secret\"}");
            }), List.of(new ResponseExpectation("/api/me").withBodyValidator(b -> b.contains("\"admin\""))),
                    Duration.ofSeconds(2));
        } catch (NetworkResponseValidationException e) {
            error = e;
        }
        assertTrue(error != null, "body validation should fail");
        assertFalse(error.getMessage().contains("top-secret"), "bodies must stay out of messages by default");
    }

    @Test
    public void stripsQueryStringsFromLoggedUrls() {
        assertEquals(NetworkResponseValidator.stripQuery("https://a/b?token=1"), "https://a/b?[redacted]");
        assertEquals(NetworkResponseValidator.stripQuery("https://a/b"), "https://a/b");
    }
}
