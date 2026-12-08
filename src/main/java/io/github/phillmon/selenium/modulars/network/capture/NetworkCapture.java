package io.github.phillmon.selenium.modulars.network.capture;

import java.util.List;
import java.util.Optional;

/**
 * Records the network traffic of one browser session. Implementations
 * exist for Chrome DevTools (Chrome and Edge), WebDriver BiDi (Firefox,
 * and Chromium with BiDi on) and an in-page recorder that works in every
 * browser, Safari included. {@link NetworkCaptures#open} picks the most
 * capable one the current driver supports.
 */
public interface NetworkCapture extends AutoCloseable {

    /** @return a short name for logs, such as "cdp", "bidi" or "in-page" */
    String name();

    /** @return every exchange recorded since the last {@link #clear()}, in no guaranteed order */
    List<CapturedExchange> exchanges();

    /**
     * Reads the response body of a recorded exchange.
     *
     * @param exchange an exchange returned by {@link #exchanges()}
     * @return the body text, or empty if this capture cannot read bodies or the body is gone
     */
    Optional<String> body(CapturedExchange exchange);

    /** @return whether {@link #body} can return response bodies at all */
    boolean supportsBodies();

    /** Forgets everything recorded so far. */
    void clear();

    /** Stops recording and releases the session. Never throws. */
    @Override
    void close();
}
