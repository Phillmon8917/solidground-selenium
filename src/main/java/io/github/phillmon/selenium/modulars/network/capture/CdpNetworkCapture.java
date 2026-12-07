package io.github.phillmon.selenium.modulars.network.capture;

import org.openqa.selenium.WebDriver;
import org.openqa.selenium.devtools.DevTools;
import org.openqa.selenium.devtools.HasDevTools;
import org.openqa.selenium.devtools.latest.network.Network;
import org.openqa.selenium.devtools.latest.network.model.RequestId;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Records traffic through Chrome DevTools, which Chrome and Edge (local or
 * on a Grid node) both speak. The only capture that can read every
 * response body, including bodies of page navigations.
 *
 * <p>This class is only loaded after {@link NetworkCaptures} has checked
 * that the selenium-devtools classes are on the classpath, so a project
 * without them, or with a Selenium version whose DevTools package
 * differs, falls back to another capture instead of failing to start.</p>
 */
final class CdpNetworkCapture implements NetworkCapture {
    private final DevTools devTools;
    private final Map<String, RequestId> rawIds = new ConcurrentHashMap<>();
    private final Map<String, String> methods = new ConcurrentHashMap<>();
    private final Map<String, CapturedExchange> exchanges = new ConcurrentHashMap<>();

    CdpNetworkCapture(WebDriver driver) {
        this.devTools = ((HasDevTools) driver).getDevTools();
        devTools.createSessionIfThereIsNotOne();
        devTools.send(Network.enable(Optional.empty(), Optional.empty(), Optional.empty(),
                Optional.empty(), Optional.empty()));
        devTools.addListener(Network.requestWillBeSent(), event -> {
            String id = event.getRequestId().toString();
            rawIds.put(id, event.getRequestId());
            methods.put(id, event.getRequest().getMethod());
        });
        devTools.addListener(Network.responseReceived(), event -> {
            String id = event.getRequestId().toString();
            rawIds.put(id, event.getRequestId());
            exchanges.put(id, new CapturedExchange(id, event.getResponse().getUrl(),
                    methods.getOrDefault(id, ""), event.getResponse().getStatus().intValue()));
        });
    }

    @Override
    public String name() {
        return "cdp";
    }

    @Override
    public List<CapturedExchange> exchanges() {
        return new ArrayList<>(exchanges.values());
    }

    @Override
    public Optional<String> body(CapturedExchange exchange) {
        RequestId id = rawIds.get(exchange.getId());
        if (id == null) {
            return Optional.empty();
        }
        try {
            Network.GetResponseBodyResponse response = devTools.send(Network.getResponseBody(id));
            String body = response.getBody();
            if (Boolean.TRUE.equals(response.getBase64Encoded())) {
                body = new String(java.util.Base64.getDecoder().decode(body), java.nio.charset.StandardCharsets.UTF_8);
            }
            return Optional.ofNullable(body);
        } catch (RuntimeException e) {
            return Optional.empty();
        }
    }

    @Override
    public boolean supportsBodies() {
        return true;
    }

    @Override
    public void clear() {
        exchanges.clear();
        methods.clear();
        rawIds.clear();
    }

    @Override
    public void close() {
        try {
            devTools.send(Network.disable());
        } catch (RuntimeException | LinkageError ignored) {
            // the session may already be gone with the browser
        }
        try {
            devTools.clearListeners();
        } catch (RuntimeException | LinkageError ignored) {
            // best effort
        }
    }
}
