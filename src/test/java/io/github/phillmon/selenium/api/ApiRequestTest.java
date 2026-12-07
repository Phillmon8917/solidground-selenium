package io.github.phillmon.selenium.api;

import com.sun.net.httpserver.HttpServer;
import io.github.phillmon.selenium.assertions.Matchers;
import org.testng.annotations.AfterClass;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertFalse;
import static org.testng.Assert.assertNull;
import static org.testng.Assert.assertThrows;
import static org.testng.Assert.assertTrue;

/** Runs the REST client against a local JDK HTTP server; no network or browser needed. */
public class ApiRequestTest {
    private HttpServer server;
    private String base;
    private final AtomicReference<String> lastAuth = new AtomicReference<>();
    private final AtomicReference<String> lastBody = new AtomicReference<>();

    @BeforeClass
    public void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/orders", exchange -> {
            lastAuth.set(exchange.getRequestHeaders().getFirst("Authorization"));
            lastBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            respond(exchange, 201, "{\"id\": 42, \"items\": [{\"sku\": \"A-1\"}], \"query\": \""
                    + exchange.getRequestURI().getRawQuery() + "\"}");
        });
        server.createContext("/redirect-away", exchange -> {
            exchange.getResponseHeaders().add("Location", "http://localhost:" + server.getAddress().getPort() + "/echo-auth");
            exchange.sendResponseHeaders(302, -1);
            exchange.close();
        });
        server.createContext("/echo-auth", exchange -> {
            String auth = exchange.getRequestHeaders().getFirst("Authorization");
            respond(exchange, 200, "{\"auth\": " + (auth == null ? "null" : "\"present\"") + "}");
        });
        server.createContext("/big", exchange -> respond(exchange, 200, "x".repeat(10_000)));
        server.start();
        base = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @AfterClass(alwaysRun = true)
    public void stopServer() {
        server.stop(0);
    }

    @Test
    public void sendsJsonAndChecksTheResponseFluently() {
        Api.given().baseUri(base).bearer("secret-token").json(Map.of("sku", "A-1"))
                .queryParam("q", "a b&c")
                .when().post("/orders")
                .then()
                .statusCode(201)
                .isSuccessful()
                .contentType("json")
                .body("id", Matchers.equalTo(42))
                .body("items.size()", Matchers.equalTo(1))
                .body("items[0].sku", Matchers.equalTo("A-1"))
                .body("query", Matchers.equalTo("q=a+b%26c"));
        assertEquals(lastAuth.get(), "Bearer secret-token");
        assertEquals(lastBody.get().replaceAll("\\s", ""), "{\"sku\":\"A-1\"}");
    }

    @Test
    public void failedCheckThrowsAssertionError() {
        ApiResponse response = Api.given().baseUri(base).post("/orders");
        assertThrows(AssertionError.class, () -> response.then().statusCode(200));
    }

    @Test
    public void dropsCredentialsWhenARedirectChangesOrigin() {
        ApiResponse response = Api.given().baseUri(base).bearer("secret").followRedirects(true).get("/redirect-away");
        assertEquals(response.statusCode(), 200);
        assertNull(response.path("auth"), "Authorization must not follow a redirect to another origin");
    }

    @Test
    public void doesNotFollowRedirectsByDefault() {
        assertEquals(Api.given().baseUri(base).get("/redirect-away").statusCode(), 302);
    }

    @Test
    public void refusesResponsesOverTheSizeLimit() {
        assertThrows(ApiException.class, () -> Api.given().baseUri(base).maxResponseBytes(1_000).get("/big"));
    }

    @Test
    public void rejectsHeaderInjection() {
        assertThrows(IllegalArgumentException.class, () -> Api.given().header("X-Test", "a\r\nInjected: yes"));
    }

    @Test
    public void fillsAndEncodesPathParams() {
        ApiRequest request = Api.given().baseUri(base).basePath("/v1").pathParam("id", "a/b c");
        assertEquals(request.buildUri("/orders/{id}").toString(), base + "/v1/orders/a%2Fb%20c");
        assertThrows(IllegalArgumentException.class, () -> request.buildUri("/orders/{missing}"));
    }

    @Test
    public void masksSecretHeadersInLogs() {
        String shown = ApiRequest.maskHeaders(Map.of("Authorization", List.of("Bearer abc"), "Accept", List.of("json")));
        assertFalse(shown.contains("abc"));
        assertTrue(shown.contains("json"));
    }

    @Test
    public void copyLeavesTheBaseUnchanged() {
        ApiRequest shared = Api.given().baseUri(base).header("X-Team", "qa");
        ApiRequest specific = Api.given(shared).header("X-Extra", "1");
        assertEquals(specific.buildUri("/x").toString(), base + "/x");
        assertEquals(shared.copy().buildUri("/x").toString(), base + "/x");
    }

    private static void respond(com.sun.net.httpserver.HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }
}
