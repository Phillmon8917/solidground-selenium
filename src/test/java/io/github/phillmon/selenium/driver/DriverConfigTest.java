package io.github.phillmon.selenium.driver;

import org.openqa.selenium.remote.AbstractDriverOptions;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.Test;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertFalse;
import static org.testng.Assert.assertNull;
import static org.testng.Assert.assertThrows;
import static org.testng.Assert.assertTrue;

public class DriverConfigTest {

    @AfterMethod(alwaysRun = true)
    public void clearProperties() {
        System.clearProperty("solidground.browser");
        System.clearProperty("solidground.grid.url");
        System.clearProperty("solidground.window");
        System.clearProperty("solidground.browsers");
    }

    @Test
    public void parsesBrowserNames() {
        assertEquals(Browser.from("Chrome"), Browser.CHROME);
        assertEquals(Browser.from("msedge"), Browser.EDGE);
        assertEquals(Browser.from("MicrosoftEdge"), Browser.EDGE);
        assertEquals(Browser.from("ff"), Browser.FIREFOX);
        assertEquals(Browser.from("safari"), Browser.SAFARI);
        assertThrows(IllegalArgumentException.class, () -> Browser.from("netscape"));
    }

    @Test
    public void readsSettingsFromSystemProperties() {
        System.setProperty("solidground.browser", "firefox");
        System.setProperty("solidground.grid.url", "http://grid:4444");
        System.setProperty("solidground.window", "1280x720");
        DriverConfig config = DriverConfig.fromEnvironment();
        assertEquals(config.getBrowser(), Browser.FIREFOX);
        assertTrue(config.isRemote());
        assertEquals(config.getWindowWidth(), 1280);
        assertEquals(config.getWindowHeight(), 720);
    }

    @Test
    public void rejectsNonHttpGridUrls() {
        assertThrows(IllegalArgumentException.class, () -> DriverConfig.builder().grid("file:///etc/passwd"));
    }

    @Test
    public void enablesBidiExceptOnSafari() {
        AbstractDriverOptions<?> firefox = DriverFactory.options(DriverConfig.builder().browser(Browser.FIREFOX).build());
        assertEquals(firefox.getCapability("webSocketUrl"), Boolean.TRUE);
        AbstractDriverOptions<?> safari = DriverFactory.options(DriverConfig.builder().browser(Browser.SAFARI).build());
        assertNull(safari.getCapability("webSocketUrl"));
    }

    @Test
    public void addsGridCapabilitiesOnlyForRemoteRuns() {
        DriverConfig remote = DriverConfig.builder().browser(Browser.EDGE).grid("http://grid:4444")
                .recordVideoOnGrid(true).sessionName("Checkout.pays").build();
        AbstractDriverOptions<?> options = DriverFactory.options(remote);
        assertEquals(options.getCapability("se:recordVideo"), Boolean.TRUE);
        assertEquals(options.getCapability("se:name"), "Checkout.pays");
        assertEquals(options.getBrowserName(), "MicrosoftEdge");

        AbstractDriverOptions<?> local = DriverFactory.options(remote.toBuilder().grid(null).build());
        assertNull(local.getCapability("se:recordVideo"));
    }

    @Test
    public void browserMatrixReadsTheConfiguredList() {
        System.setProperty("solidground.browsers", "chrome, firefox, chrome");
        assertEquals(BrowserMatrix.configured().size(), 2);
        assertEquals(BrowserMatrix.browsers().length, 2);
        assertFalse(BrowserMatrix.configured().contains(Browser.SAFARI));
    }

    @Test
    public void onlyKnownTemporaryStartFailuresAreRetried() {
        assertTrue(DriverFactory.isTransientStartFailure(
                new org.openqa.selenium.SessionNotCreatedException("session not created\nfrom chrome not reachable")));
        assertFalse(DriverFactory.isTransientStartFailure(
                new org.openqa.selenium.SessionNotCreatedException("This version of ChromeDriver only supports Chrome 147")));
    }
}
