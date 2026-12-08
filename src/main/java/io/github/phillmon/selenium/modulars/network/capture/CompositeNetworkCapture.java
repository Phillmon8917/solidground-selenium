package io.github.phillmon.selenium.modulars.network.capture;

import java.util.List;
import java.util.Optional;

/**
 * Pairs a capture that sees every request but no bodies (BiDi) with the
 * in-page recorder, which can read the bodies of script calls. Requests
 * come from the primary capture; body checks fall back to the recorder.
 */
final class CompositeNetworkCapture implements NetworkCapture {
    private final NetworkCapture primary;
    private final InPageNetworkCapture bodies;

    CompositeNetworkCapture(NetworkCapture primary, InPageNetworkCapture bodies) {
        this.primary = primary;
        this.bodies = bodies;
    }

    @Override
    public String name() {
        return primary.name() + "+in-page";
    }

    @Override
    public List<CapturedExchange> exchanges() {
        bodies.install();
        return primary.exchanges();
    }

    @Override
    public Optional<String> body(CapturedExchange exchange) {
        Optional<String> body = primary.body(exchange);
        return body.isPresent() ? body : bodies.bodyMatching(exchange);
    }

    @Override
    public boolean supportsBodies() {
        return true;
    }

    @Override
    public void clear() {
        primary.clear();
        bodies.clear();
    }

    @Override
    public void close() {
        primary.close();
        bodies.close();
    }
}
