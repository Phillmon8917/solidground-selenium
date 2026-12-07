package io.github.phillmon.selenium.modulars.network.capture;

import java.util.Objects;

/**
 * One request and its response as seen by a {@link NetworkCapture},
 * described the same way whichever browser or protocol recorded it, so
 * the validation logic never depends on Chrome DevTools, WebDriver BiDi
 * or the in-page recorder.
 */
public final class CapturedExchange {
    private final String id;
    private final String url;
    private final String method;
    private final int status;

    /**
     * @param id     an id unique within the capture that recorded it
     * @param url    the response url
     * @param method the request method, such as GET or POST
     * @param status the HTTP status code, or 0 if no response arrived
     */
    public CapturedExchange(String id, String url, String method, int status) {
        this.id = Objects.requireNonNull(id, "id");
        this.url = url == null ? "" : url;
        this.method = method == null ? "" : method;
        this.status = status;
    }

    /** @return the id unique within the capture that recorded this exchange */
    public String getId() {
        return id;
    }

    /** @return the response url */
    public String getUrl() {
        return url;
    }

    /** @return the request method, such as GET or POST */
    public String getMethod() {
        return method;
    }

    /** @return the HTTP status code, or 0 if no response arrived */
    public int getStatus() {
        return status;
    }

    @Override
    public String toString() {
        return method + " " + url + " -> " + (status == 0 ? "PENDING" : String.valueOf(status));
    }
}
