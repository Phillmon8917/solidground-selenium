package io.github.phillmon.selenium.api;

import org.openqa.selenium.json.Json;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * A completed HTTP response. The body is read fully, so it can be read
 * as text, JSON or bytes any number of times. Start checks with
 * {@link #then()}.
 */
public final class ApiResponse {
    private static final Json JSON = new Json();

    private final String method;
    private final String url;
    private final int status;
    private final Map<String, List<String>> headers;
    private final byte[] body;
    private final Duration time;
    private Object parsed;
    private boolean parsedDone;

    ApiResponse(String method, String url, int status, Map<String, List<String>> headers, byte[] body, Duration time) {
        this.method = method;
        this.url = url;
        this.status = status;
        Map<String, List<String>> caseless = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        headers.forEach((k, v) -> {
            if (k != null) {
                caseless.put(k, List.copyOf(v));
            }
        });
        this.headers = java.util.Collections.unmodifiableMap(caseless);
        this.body = body;
        this.time = time;
    }

    public int statusCode() {
        return status;
    }

    public String method() {
        return method;
    }

    /** @return the url that answered, after any redirects */
    public String url() {
        return url;
    }

    /** @return every header, with case-insensitive names */
    public Map<String, List<String>> headers() {
        return headers;
    }

    /** @return the first value of a header, if present */
    public Optional<String> header(String name) {
        List<String> values = headers.get(name);
        return values == null || values.isEmpty() ? Optional.empty() : Optional.of(values.get(0));
    }

    public Optional<String> contentType() {
        return header("Content-Type");
    }

    public byte[] bodyBytes() {
        return body.clone();
    }

    /** @return the body as text, decoded with the charset the server declared, UTF-8 otherwise */
    public String body() {
        return new String(body, charset());
    }

    /** @return the body parsed as JSON: maps, lists, strings, numbers, booleans or null */
    public synchronized Object json() {
        if (!parsedDone) {
            String text = body().trim();
            try {
                parsed = text.isEmpty() ? null : JSON.toType(text, Object.class);
            } catch (RuntimeException e) {
                throw new IllegalStateException("Response body is not valid JSON (" + e.getMessage() + ")", e);
            }
            parsedDone = true;
        }
        return parsed;
    }

    /** @return the value at a {@link JsonPath} in the JSON body */
    public Object path(String path) {
        return JsonPath.read(json(), path);
    }

    /** @return the value at a path, converted to the type */
    @SuppressWarnings("unchecked")
    public <T> T path(String path, Class<T> type) {
        Object value = path(path);
        if (value == null || type.isInstance(value)) {
            return (T) value;
        }
        return JSON.toType(JSON.toJson(value), type);
    }

    /** @return the JSON body converted into a class, record or map type */
    public <T> T as(Class<T> type) {
        return JSON.toType(body(), type);
    }

    /** @return how long the request took, including redirects */
    public Duration time() {
        return time;
    }

    /** @return fluent checks on this response */
    public ApiAssert then() {
        return new ApiAssert(this);
    }

    private Charset charset() {
        return contentType().map(ct -> {
            for (String part : ct.split(";")) {
                String p = part.trim().toLowerCase(Locale.ROOT);
                if (p.startsWith("charset=")) {
                    try {
                        return Charset.forName(p.substring(8).replace("\"", ""));
                    } catch (RuntimeException ignored) {
                        return StandardCharsets.UTF_8;
                    }
                }
            }
            return StandardCharsets.UTF_8;
        }).orElse(StandardCharsets.UTF_8);
    }

    @Override
    public String toString() {
        return method + " " + ApiRequest.redact(url) + " -> " + status + " in " + time.toMillis() + " ms";
    }
}
