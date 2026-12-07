package io.github.phillmon.selenium.modulars.network.capture;

import org.openqa.selenium.WebDriver;
import org.openqa.selenium.bidi.module.Network;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Records traffic through WebDriver BiDi, the W3C protocol that Firefox,
 * Chrome and Edge all implement. Needs a driver started with BiDi on
 * (capability {@code webSocketUrl=true}); {@code SolidDriver} does that
 * by default. BiDi does not yet give response bodies in every browser,
 * so this capture is paired with {@link InPageNetworkCapture} for body
 * checks; see {@link CompositeNetworkCapture}.
 */
final class BidiNetworkCapture implements NetworkCapture {
    private final Network network;
    private final Map<String, CapturedExchange> exchanges = new ConcurrentHashMap<>();

    BidiNetworkCapture(WebDriver driver) {
        this.network = new Network(driver);
        network.onResponseCompleted(details -> {
            String id = details.getRequest().getRequestId();
            exchanges.put(id, new CapturedExchange(id, details.getResponseData().getUrl(),
                    details.getRequest().getMethod(), (int) details.getResponseData().getStatus()));
        });
    }

    @Override
    public String name() {
        return "bidi";
    }

    @Override
    public List<CapturedExchange> exchanges() {
        return new ArrayList<>(exchanges.values());
    }

    @Override
    public Optional<String> body(CapturedExchange exchange) {
        return Optional.empty();
    }

    @Override
    public boolean supportsBodies() {
        return false;
    }

    @Override
    public void clear() {
        exchanges.clear();
    }

    @Override
    public void close() {
        try {
            network.close();
        } catch (RuntimeException | LinkageError ignored) {
            // the browser may already be closed
        }
    }
}
