package io.github.phillmon.selenium.driver;

import io.github.phillmon.selenium.a11y.AccessibilityCheck;
import io.github.phillmon.selenium.a11y.AccessibilityReport;
import io.github.phillmon.selenium.modulars.network.capture.CapturedExchange;
import io.github.phillmon.selenium.modulars.network.capture.NetworkCapture;
import io.github.phillmon.selenium.modulars.network.capture.NetworkCaptures;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebDriver;
import org.testng.annotations.Listeners;
import org.testng.annotations.Test;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;

import static org.testng.Assert.assertFalse;
import static org.testng.Assert.assertNotNull;
import static org.testng.Assert.assertTrue;

/**
 * Runs once per browser in solidground.browsers, locally or on Grid, to
 * prove the cross-browser features work everywhere. Uses data: pages so
 * it needs no web server and works from inside a Grid container.
 */
@Test(groups = "browser")
@Listeners(SolidDriverListener.class)
public class CrossBrowserSmokeTest {
    private static final String PAGE = "data:text/html;charset=utf-8,"
            + URLEncoder.encode("<html><head><title>t</title></head><body><main><h1>Hi</h1>"
            + "<img src='data:image/gif;base64,R0lGODlhAQABAAAAACw='></main></body></html>", StandardCharsets.UTF_8)
            .replace("+", "%20");

    @Test(dataProvider = "browsers", dataProviderClass = BrowserMatrix.class)
    public void networkCaptureOpensInEveryBrowser(Browser browser) {
        WebDriver driver = SolidDriver.get();
        driver.get(PAGE);
        try (NetworkCapture capture = NetworkCaptures.open(driver)) {
            assertNotNull(capture.name());
        }
    }

    @Test(dataProvider = "browsers", dataProviderClass = BrowserMatrix.class)
    public void inPageRecorderSeesFetchCallsAndBodies(Browser browser) throws InterruptedException {
        WebDriver driver = SolidDriver.get();
        driver.get(PAGE);
        try (NetworkCapture capture = NetworkCaptures.open(driver, NetworkCaptures.Mode.IN_PAGE)) {
            // The page itself must make the call, as real apps do: Firefox runs WebDriver scripts in an
            // isolated sandbox, so a fetch called directly from executeScript would bypass the page.
            ((JavascriptExecutor) driver).executeScript(
                    "var b = document.createElement('button'); b.id = 'sg-go'; b.textContent = 'go';"
                    + "b.setAttribute('onclick', \"fetch('data:application/json,%7B%22ok%22%3Atrue%7D').then(r => r.text())\");"
                    + "document.body.appendChild(b);");
            driver.findElement(org.openqa.selenium.By.id("sg-go")).click();
            Optional<CapturedExchange> seen = Optional.empty();
            for (int i = 0; i < 20 && seen.isEmpty(); i++) {
                Thread.sleep(100);
                List<CapturedExchange> exchanges = capture.exchanges();
                seen = exchanges.stream().filter(e -> e.getStatus() == 200).findFirst();
            }
            assertTrue(seen.isPresent(), "fetch was not recorded in " + browser + "; saw " + capture.exchanges());
            Optional<String> body = Optional.empty();
            for (int i = 0; i < 20 && body.isEmpty(); i++) {
                body = capture.body(seen.get());
                Thread.sleep(50);
            }
            assertTrue(body.orElse("").contains("\"ok\""), "body was not recorded in " + browser);
        }
    }

    @Test(dataProvider = "browsers", dataProviderClass = BrowserMatrix.class)
    public void accessibilityCheckFindsTheMissingAltText(Browser browser) {
        WebDriver driver = SolidDriver.get();
        driver.get(PAGE);
        AccessibilityReport report = AccessibilityCheck.on(driver).run();
        assertFalse(report.violations().isEmpty(), "expected axe to flag the image without alt text");
        assertTrue(report.violations().stream().anyMatch(v -> v.ruleId().equals("image-alt")), report.summary());
    }
}
