package io.github.phillmon.selenium.support;

import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

/**
 * Serves small test pages over http. Browsers on Selenium Grid reach it
 * through {@code -Dsolidground.test.host} (the address of this machine as
 * the Grid sees it); local browsers use 127.0.0.1.
 */
public final class TestPageServer implements AutoCloseable {
    private final HttpServer server;
    private final String base;

    public TestPageServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("0.0.0.0", 0), 0);
        server.start();
        String host = System.getProperty("solidground.test.host", "127.0.0.1");
        base = "http://" + host + ":" + server.getAddress().getPort();
    }

    /** Serves a fixed body at a path. */
    public TestPageServer route(String path, int status, String contentType, String body) {
        server.createContext(path, exchange -> {
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", contentType);
            exchange.sendResponseHeaders(status, bytes.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        });
        return this;
    }

    public String url(String path) {
        return base + path;
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
