package io.github.phillmon.selenium.modulars.network;

import com.sun.net.httpserver.HttpServer;
import io.github.phillmon.selenium.driver.DriverConfig;
import io.github.phillmon.selenium.driver.DriverFactory;
import io.github.phillmon.selenium.modulars.network.capture.NetworkCaptures;
import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import org.testng.SkipException;
import org.testng.annotations.AfterClass;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;

import static org.testng.Assert.assertThrows;

/**
 * Validates real traffic end to end with every capture mode the local
 * browser supports, against a local server. Skipped on Grid, where the
 * browser cannot reach this machine's localhost.
 */
@Test(groups = "browser")
public class NetworkCaptureModesRealBrowserTest {
    private HttpServer server;
    private String base;
    private WebDriver driver;

    @BeforeClass
    public void start() throws IOException {
        if (DriverConfig.fromEnvironment().isRemote()) {
            throw new SkipException("needs a local browser that can reach localhost");
        }
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/page", ex -> send(ex, 200, "text/html",
                "<html><body><button id='go' onclick=\"fetch('/api/orders',{method:'POST'})"
                        + ".then(r=>r.text()).then(t=>document.getElementById('out').textContent=t)\">Go</button>"
                        + "<p id='out'></p></body></html>"));
        server.createContext("/api/orders", ex -> send(ex, 201, "application/json", "{\"orderId\":7}"));
        server.start();
        base = "http://127.0.0.1:" + server.getAddress().getPort();
        driver = DriverFactory.create(DriverConfig.fromEnvironment());
    }

    @AfterClass(alwaysRun = true)
    public void stop() {
        if (driver != null) driver.quit();
        if (server != null) server.stop(0);
    }

    @DataProvider(parallel = false)
    public Object[][] modes() {
        if (driver == null) {
            return new Object[0][];   // the class was skipped, for example on Grid
        }
        boolean chromium = NetworkCaptures.isChromiumDriver(driver);
        return chromium
                // in-page first: the BiDi mode installs the recorder as a preload script, which would hide
                // a broken in-page install in later runs on the same browser
                ? new Object[][]{{NetworkCaptures.Mode.IN_PAGE}, {NetworkCaptures.Mode.CDP}, {NetworkCaptures.Mode.BIDI}, {NetworkCaptures.Mode.AUTO}}
                : new Object[][]{{NetworkCaptures.Mode.IN_PAGE}, {NetworkCaptures.Mode.BIDI}, {NetworkCaptures.Mode.AUTO}};
    }

    @Test(dataProvider = "modes")
    public void validatesStatusAndBody(NetworkCaptures.Mode mode) {
        driver.get(base + "/page");
        NetworkResponseValidator validator = new NetworkResponseValidator(driver, NetworkCaptures.open(driver, mode));
        try {
            validator.validateActionsAndResponses(
                    List.of(() -> driver.findElement(By.id("go")).click()),
                    List.of(new ResponseExpectation("/api/orders", "POST", 201)
                            .withBodyValidator(body -> body.contains("\"orderId\":7"))),
                    Duration.ofSeconds(10));
        } finally {
            validator.close();
        }
    }

    @Test(dataProvider = "modes")
    public void reportsAWrongStatus(NetworkCaptures.Mode mode) {
        driver.get(base + "/page");
        NetworkResponseValidator validator = new NetworkResponseValidator(driver, NetworkCaptures.open(driver, mode));
        try {
            assertThrows(NetworkResponseValidationException.class, () -> validator.validateActionsAndResponses(
                    List.of(() -> driver.findElement(By.id("go")).click()),
                    List.of(new ResponseExpectation("/api/orders", "POST", List.of(200))),
                    Duration.ofSeconds(10)));
        } finally {
            validator.close();
        }
    }

    private static void send(com.sun.net.httpserver.HttpExchange ex, int status, String type, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("Content-Type", type);
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = ex.getResponseBody()) {
            out.write(bytes);
        }
    }
}
