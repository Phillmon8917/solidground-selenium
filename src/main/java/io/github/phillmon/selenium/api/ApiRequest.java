package io.github.phillmon.selenium.api;

import io.github.phillmon.selenium.utils.logging.LoggerUtil;
import io.github.phillmon.selenium.utils.timeout.TimeoutUtil;
import org.openqa.selenium.Cookie;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.json.Json;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.StringJoiner;

/**
 * Describes one HTTP request and sends it. Start one with
 * {@link Api#given()}; every setter returns this request, so calls chain.
 * A request is cheap to {@link #copy()}, which makes a shared base
 * (base uri, auth, headers) easy to reuse across tests and threads.
 *
 * <h2>Safety</h2>
 * <ul>
 *   <li>Authorization, Cookie, API-key and token headers are masked in logs.</li>
 *   <li>Redirects are off by default; when on, credentials and cookies are dropped on a
 *       redirect to another origin, and an https request is never redirected to http.</li>
 *   <li>Browser cookies are only attached when the request goes to the exact origin
 *       (scheme, host, port) the browser has open, and Secure cookies only over https.</li>
 *   <li>Responses larger than 50 MB are refused unless a different limit is set.</li>
 * </ul>
 */
public final class ApiRequest {
    private static final Json JSON = new Json();
    private static final Set<String> SECRET_HEADERS = Set.of("authorization", "proxy-authorization", "cookie",
            "set-cookie", "x-api-key", "api-key", "x-auth-token", "x-csrf-token", "x-xsrf-token");
    private static final int MAX_REDIRECTS = 5;

    private String baseUri = "";
    private String basePath = "";
    private final Map<String, List<String>> headers = new LinkedHashMap<>();
    private final Map<String, List<String>> queryParams = new LinkedHashMap<>();
    private final Map<String, String> pathParams = new LinkedHashMap<>();
    private final Map<String, String> formParams = new LinkedHashMap<>();
    private final Map<String, String> cookies = new LinkedHashMap<>();
    private byte[] body;
    private Duration timeout = TimeoutUtil.adjust(Duration.ofSeconds(30));
    private boolean followRedirects;
    private long maxResponseBytes = 50L * 1024 * 1024;
    private WebDriver browser;

    ApiRequest() {
    }

    /** @return an independent copy, so a shared base request can be specialised per test */
    public ApiRequest copy() {
        ApiRequest c = new ApiRequest();
        c.baseUri = baseUri;
        c.basePath = basePath;
        headers.forEach((k, v) -> c.headers.put(k, new ArrayList<>(v)));
        queryParams.forEach((k, v) -> c.queryParams.put(k, new ArrayList<>(v)));
        c.pathParams.putAll(pathParams);
        c.formParams.putAll(formParams);
        c.cookies.putAll(cookies);
        c.body = body == null ? null : body.clone();
        c.timeout = timeout;
        c.followRedirects = followRedirects;
        c.maxResponseBytes = maxResponseBytes;
        c.browser = browser;
        return c;
    }

    /** Sets the scheme, host and optional port, such as {@code https://api.example.com}. */
    public ApiRequest baseUri(String baseUri) {
        URI uri = URI.create(baseUri);
        if (uri.getScheme() == null || uri.getHost() == null) {
            throw new IllegalArgumentException("baseUri must be absolute, such as https://api.example.com");
        }
        this.baseUri = baseUri.endsWith("/") ? baseUri.substring(0, baseUri.length() - 1) : baseUri;
        return this;
    }

    /** Sets a path prefix added before every request path, such as {@code /v2}. */
    public ApiRequest basePath(String basePath) {
        this.basePath = basePath == null ? "" : basePath;
        return this;
    }

    public ApiRequest header(String name, Object value) {
        requireHeaderSafe(name, value);
        headers.computeIfAbsent(name, k -> new ArrayList<>()).add(String.valueOf(value));
        return this;
    }

    public ApiRequest headers(Map<String, ?> values) {
        values.forEach(this::header);
        return this;
    }

    public ApiRequest accept(String mediaType) {
        headers.remove("Accept");
        return header("Accept", mediaType);
    }

    public ApiRequest contentType(String mediaType) {
        headers.remove("Content-Type");
        return header("Content-Type", mediaType);
    }

    public ApiRequest queryParam(String name, Object value) {
        queryParams.computeIfAbsent(name, k -> new ArrayList<>()).add(String.valueOf(value));
        return this;
    }

    /** Fills a {@code {name}} placeholder in the path; the value is URL-encoded. */
    public ApiRequest pathParam(String name, Object value) {
        pathParams.put(name, String.valueOf(value));
        return this;
    }

    /** Adds an application/x-www-form-urlencoded field; replaces any body. */
    public ApiRequest formParam(String name, Object value) {
        formParams.put(name, String.valueOf(value));
        body = null;
        return this;
    }

    public ApiRequest cookie(String name, String value) {
        cookies.put(name, value);
        return this;
    }

    /** Sends {@code Authorization: Bearer <token>}; the token is masked in logs. */
    public ApiRequest bearer(String token) {
        headers.remove("Authorization");
        return header("Authorization", "Bearer " + token);
    }

    /** Sends HTTP basic auth; only use it over https. */
    public ApiRequest basicAuth(String user, String password) {
        headers.remove("Authorization");
        String encoded = Base64.getEncoder().encodeToString((user + ":" + password).getBytes(StandardCharsets.UTF_8));
        return header("Authorization", "Basic " + encoded);
    }

    /** Sends a text body as-is. */
    public ApiRequest body(String text) {
        this.body = text.getBytes(StandardCharsets.UTF_8);
        formParams.clear();
        return this;
    }

    /** Sends raw bytes. */
    public ApiRequest body(byte[] bytes) {
        this.body = bytes.clone();
        formParams.clear();
        return this;
    }

    /** Sends an object (map, list, record or bean) as JSON and sets Content-Type to JSON if unset. */
    public ApiRequest json(Object value) {
        body(JSON.toJson(value));
        if (!hasHeader("Content-Type")) {
            contentType("application/json");
        }
        return this;
    }

    public ApiRequest timeout(Duration timeout) {
        this.timeout = timeout;
        return this;
    }

    /** Follows up to 5 redirects, dropping credentials when the origin changes. */
    public ApiRequest followRedirects(boolean follow) {
        this.followRedirects = follow;
        return this;
    }

    public ApiRequest maxResponseBytes(long limit) {
        if (limit <= 0) {
            throw new IllegalArgumentException("limit must be positive");
        }
        this.maxResponseBytes = limit;
        return this;
    }

    /**
     * Reuses the browser's login: sends the browser's cookies, but only
     * to the exact origin the browser has open.
     */
    public ApiRequest cookiesFrom(WebDriver driver) {
        this.browser = driver;
        return this;
    }

    /** @return this, for readability: {@code given()...when().get("/x")} */
    public ApiRequest when() {
        return this;
    }

    public ApiResponse get(String path) {
        return send("GET", path);
    }

    public ApiResponse post(String path) {
        return send("POST", path);
    }

    public ApiResponse put(String path) {
        return send("PUT", path);
    }

    public ApiResponse patch(String path) {
        return send("PATCH", path);
    }

    public ApiResponse delete(String path) {
        return send("DELETE", path);
    }

    public ApiResponse head(String path) {
        return send("HEAD", path);
    }

    public ApiResponse options(String path) {
        return send("OPTIONS", path);
    }

    /** Sends the request with any method. */
    public ApiResponse send(String method, String path) {
        String verb = method.toUpperCase(Locale.ROOT);
        URI uri = buildUri(path);
        byte[] payload = payload();
        long started = System.nanoTime();
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(timeout)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();

        Map<String, List<String>> sendHeaders = new LinkedHashMap<>();
        headers.forEach((k, v) -> sendHeaders.put(k, new ArrayList<>(v)));
        String cookieHeader = cookieHeader(uri);
        if (!cookieHeader.isEmpty()) {
            sendHeaders.put("Cookie", List.of(cookieHeader));
        }
        if (!formParams.isEmpty() && !hasHeader("Content-Type")) {
            sendHeaders.put("Content-Type", List.of("application/x-www-form-urlencoded"));
        }

        try {
            URI current = uri;
            String currentMethod = verb;
            byte[] currentPayload = payload;
            for (int hop = 0; ; hop++) {
                HttpRequest.Builder builder = HttpRequest.newBuilder(current).timeout(timeout);
                sendHeaders.forEach((k, values) -> values.forEach(v -> builder.header(k, v)));
                builder.method(currentMethod, currentPayload == null
                        ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofByteArray(currentPayload));
                HttpResponse<java.io.InputStream> raw = client.send(builder.build(),
                        HttpResponse.BodyHandlers.ofInputStream());
                int status = raw.statusCode();
                String location = raw.headers().firstValue("Location").orElse(null);
                if (followRedirects && location != null && status >= 300 && status < 400 && status != 304) {
                    raw.body().close();
                    if (hop >= MAX_REDIRECTS) {
                        throw new ApiException("More than " + MAX_REDIRECTS + " redirects from " + redact(uri.toString()));
                    }
                    URI next = current.resolve(location);
                    if ("https".equalsIgnoreCase(current.getScheme()) && !"https".equalsIgnoreCase(next.getScheme())) {
                        throw new ApiException("Refused redirect from https to " + next.getScheme() + ": " + redact(next.toString()));
                    }
                    if (!sameOrigin(current, next)) {
                        sendHeaders.keySet().removeIf(k -> SECRET_HEADERS.contains(k.toLowerCase(Locale.ROOT)));
                    }
                    if (status == 303 || ((status == 301 || status == 302) && "POST".equals(currentMethod))) {
                        currentMethod = "GET";
                        currentPayload = null;
                        sendHeaders.keySet().removeIf(k -> k.equalsIgnoreCase("Content-Type"));
                    }
                    current = next;
                    continue;
                }
                byte[] responseBody = readLimited(raw.body());
                Duration took = Duration.ofNanos(System.nanoTime() - started);
                ApiResponse response = new ApiResponse(verb, current.toString(), status, raw.headers().map(),
                        responseBody, took);
                LoggerUtil.info("API " + response + " | headers " + maskHeaders(sendHeaders));
                return response;
            }
        } catch (IOException e) {
            throw new ApiException(verb + " " + redact(uri.toString()) + " failed: " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ApiException(verb + " " + redact(uri.toString()) + " was interrupted", e);
        }
    }

    private byte[] readLimited(java.io.InputStream in) throws IOException {
        try (in) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[16 * 1024];
            long total = 0;
            int read;
            while ((read = in.read(buffer)) != -1) {
                total += read;
                if (total > maxResponseBytes) {
                    throw new ApiException("Response passed the " + maxResponseBytes + " byte limit");
                }
                out.write(buffer, 0, read);
            }
            return out.toByteArray();
        }
    }

    private byte[] payload() {
        if (!formParams.isEmpty()) {
            StringJoiner joiner = new StringJoiner("&");
            formParams.forEach((k, v) -> joiner.add(encode(k) + "=" + encode(v)));
            return joiner.toString().getBytes(StandardCharsets.UTF_8);
        }
        return body;
    }

    URI buildUri(String path) {
        String p = path == null ? "" : path;
        for (Map.Entry<String, String> e : pathParams.entrySet()) {
            p = p.replace("{" + e.getKey() + "}", encode(e.getValue()).replace("+", "%20"));
        }
        if (p.matches(".*\\{[^}]+}.*")) {
            throw new IllegalArgumentException("Path has a placeholder with no pathParam: " + p);
        }
        String full;
        if (p.startsWith("http://") || p.startsWith("https://")) {
            full = p;
        } else {
            if (baseUri.isEmpty()) {
                throw new IllegalArgumentException("Set baseUri(...) or pass an absolute url");
            }
            String prefix = basePath.isEmpty() ? "" : (basePath.startsWith("/") ? basePath : "/" + basePath);
            if (prefix.endsWith("/")) {
                prefix = prefix.substring(0, prefix.length() - 1);
            }
            full = baseUri + prefix + (p.isEmpty() || p.startsWith("/") ? p : "/" + p);
        }
        if (!queryParams.isEmpty()) {
            StringJoiner joiner = new StringJoiner("&");
            queryParams.forEach((k, values) -> values.forEach(v -> joiner.add(encode(k) + "=" + encode(v))));
            full += (full.contains("?") ? "&" : "?") + joiner;
        }
        return URI.create(full);
    }

    private String cookieHeader(URI target) {
        List<String> parts = new ArrayList<>();
        cookies.forEach((k, v) -> parts.add(k + "=" + v));
        if (browser != null) {
            URI page;
            try {
                page = URI.create(browser.getCurrentUrl());
            } catch (RuntimeException e) {
                page = null;
            }
            if (page != null && sameOrigin(page, target)) {
                boolean https = "https".equalsIgnoreCase(target.getScheme());
                for (Cookie c : browser.manage().getCookies()) {
                    if (https || !c.isSecure()) {
                        parts.add(c.getName() + "=" + c.getValue());
                    }
                }
            } else {
                LoggerUtil.warning("Not sending browser cookies to " + redact(target.toString())
                        + ": it is not the origin the browser has open");
            }
        }
        return String.join("; ", parts);
    }

    private boolean hasHeader(String name) {
        return headers.keySet().stream().anyMatch(k -> k.equalsIgnoreCase(name));
    }

    static boolean sameOrigin(URI a, URI b) {
        return a.getScheme() != null && a.getScheme().equalsIgnoreCase(b.getScheme())
                && a.getHost() != null && a.getHost().equalsIgnoreCase(b.getHost())
                && port(a) == port(b);
    }

    private static int port(URI uri) {
        return uri.getPort() != -1 ? uri.getPort() : "https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80;
    }

    static String maskHeaders(Map<String, List<String>> headers) {
        Map<String, Object> shown = new LinkedHashMap<>();
        headers.forEach((k, v) -> shown.put(k, SECRET_HEADERS.contains(k.toLowerCase(Locale.ROOT)) ? "[masked]" : v));
        return shown.toString();
    }

    static String redact(String url) {
        int q = url.indexOf('?');
        return q >= 0 ? url.substring(0, q) + "?[redacted]" : url;
    }

    private static void requireHeaderSafe(String name, Object value) {
        if (name == null || name.isBlank() || !name.matches("[!#$%&'*+.^_`|~0-9A-Za-z-]+")) {
            throw new IllegalArgumentException("Invalid header name: " + name);
        }
        String v = String.valueOf(value);
        if (v.indexOf('\r') >= 0 || v.indexOf('\n') >= 0) {
            throw new IllegalArgumentException("Header " + name + " contains a line break");
        }
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
