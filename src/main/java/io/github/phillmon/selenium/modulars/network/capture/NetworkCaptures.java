package io.github.phillmon.selenium.modulars.network.capture;

import io.github.phillmon.selenium.utils.logging.LoggerUtil;
import org.openqa.selenium.Capabilities;
import org.openqa.selenium.HasCapabilities;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.bidi.HasBiDi;
import org.openqa.selenium.devtools.HasDevTools;
import org.openqa.selenium.remote.Augmenter;
import org.openqa.selenium.remote.RemoteWebDriver;

import java.util.Locale;

/**
 * Chooses how to record network traffic for a driver, so network
 * validation works in Chrome, Edge, Firefox and Safari, locally or on a
 * Selenium Grid, and keeps working when the project uses a different
 * Selenium version than this library was built with.
 *
 * <p>In {@link Mode#AUTO} the order is: Chrome DevTools for Chromium
 * browsers (full bodies), then WebDriver BiDi plus the in-page recorder,
 * then the in-page recorder alone. Each step that fails, for example
 * because a class is missing from the project's Selenium version, falls
 * through to the next instead of failing the test. Force a mode with the
 * system property or environment variable
 * {@code solidground.network.capture} / {@code SOLIDGROUND_NETWORK_CAPTURE}
 * set to auto, cdp, bidi or in-page.</p>
 */
public final class NetworkCaptures {

    /** Which recording method to use. */
    public enum Mode { AUTO, CDP, BIDI, IN_PAGE }

    private NetworkCaptures() {
    }

    /**
     * Opens a capture using the configured mode, AUTO unless set.
     *
     * @param driver the browser session to record
     * @return an open capture; close it when done
     */
    public static NetworkCapture open(WebDriver driver) {
        return open(driver, configuredMode());
    }

    /**
     * Opens a capture with the given mode.
     *
     * @param driver the browser session to record
     * @param mode   which recording method to use
     * @return an open capture; close it when done
     */
    public static NetworkCapture open(WebDriver driver, Mode mode) {
        if (driver == null) {
            throw new IllegalArgumentException("driver must not be null");
        }
        WebDriver target = augmentIfRemote(driver);
        NetworkCapture capture = switch (mode) {
            case CDP -> openCdp(target);
            case BIDI -> openBidi(target);
            case IN_PAGE -> new InPageNetworkCapture(target);
            case AUTO -> openAuto(target);
        };
        LoggerUtil.info("Network capture using " + capture.name() + " for " + browserName(target));
        return capture;
    }

    private static NetworkCapture openAuto(WebDriver driver) {
        if (isChromium(driver) && classPresent("org.openqa.selenium.devtools.latest.network.Network")) {
            try {
                return openCdp(driver);
            } catch (RuntimeException | LinkageError e) {
                LoggerUtil.warning("Chrome DevTools capture unavailable (" + e.getMessage()
                        + "); trying WebDriver BiDi");
            }
        }
        if (hasBidi(driver)) {
            try {
                return openBidi(driver);
            } catch (RuntimeException | LinkageError e) {
                LoggerUtil.warning("WebDriver BiDi capture unavailable (" + e.getMessage()
                        + "); using the in-page recorder");
            }
        }
        return new InPageNetworkCapture(driver);
    }

    private static NetworkCapture openCdp(WebDriver driver) {
        if (!(driver instanceof HasDevTools)) {
            throw new IllegalStateException("Chrome DevTools capture needs a Chromium browser (Chrome or Edge), but got "
                    + browserName(driver));
        }
        return new CdpNetworkCapture(driver);
    }

    private static NetworkCapture openBidi(WebDriver driver) {
        if (!hasBidi(driver)) {
            throw new IllegalStateException("WebDriver BiDi is not enabled for this session. Start the browser with "
                    + "the capability webSocketUrl=true (SolidDriver does this by default).");
        }
        InPageNetworkCapture bodies = new InPageNetworkCapture(driver);
        installPreloadRecorder(driver);
        return new CompositeNetworkCapture(new BidiNetworkCapture(driver), bodies);
    }

    /** Keeps the in-page recorder across navigations where BiDi preload scripts are available. */
    private static void installPreloadRecorder(WebDriver driver) {
        try {
            new org.openqa.selenium.bidi.module.Script(driver).addPreloadScript(InPageNetworkCapture.RECORDER);
        } catch (RuntimeException | LinkageError e) {
            LoggerUtil.info("BiDi preload scripts unavailable; the body recorder is re-installed after each navigation");
        }
    }

    private static boolean hasBidi(WebDriver driver) {
        try {
            if (!(driver instanceof HasBiDi bidi)) {
                return false;
            }
            bidi.getBiDi();
            return true;
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    private static WebDriver augmentIfRemote(WebDriver driver) {
        if (driver instanceof RemoteWebDriver && !(driver instanceof HasDevTools) && !(driver instanceof HasBiDi)) {
            try {
                return new Augmenter().augment(driver);
            } catch (RuntimeException | LinkageError e) {
                LoggerUtil.warning("Could not augment the remote driver (" + e.getMessage() + ")");
            }
        }
        return driver;
    }

    /**
     * @param driver a browser session
     * @return whether it is Chrome or Edge, which support the Chrome DevTools capture
     */
    public static boolean isChromiumDriver(WebDriver driver) {
        return isChromium(driver);
    }

    static boolean isChromium(WebDriver driver) {
        String name = browserName(driver).toLowerCase(Locale.ROOT);
        return name.contains("chrome") || name.contains("edge") || name.equals("msedge");
    }

    static String browserName(WebDriver driver) {
        if (driver instanceof HasCapabilities withCaps) {
            Capabilities caps = withCaps.getCapabilities();
            if (caps != null && caps.getBrowserName() != null) {
                return caps.getBrowserName();
            }
        }
        return driver.getClass().getSimpleName();
    }

    static Mode configuredMode() {
        String value = System.getProperty("solidground.network.capture");
        if (value == null) {
            value = System.getenv("SOLIDGROUND_NETWORK_CAPTURE");
        }
        if (value == null || value.isBlank()) {
            return Mode.AUTO;
        }
        try {
            return Mode.valueOf(value.trim().toUpperCase(Locale.ROOT).replace('-', '_'));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("solidground.network.capture must be auto, cdp, bidi or in-page, not '"
                    + value + "'");
        }
    }

    static boolean classPresent(String className) {
        try {
            Class.forName(className, false, NetworkCaptures.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException | LinkageError e) {
            return false;
        }
    }
}
