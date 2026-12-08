package io.github.phillmon.selenium.driver;

import io.github.phillmon.selenium.utils.logging.LoggerUtil;
import org.openqa.selenium.WebDriver;

import java.util.Optional;

/**
 * Holds one browser per test thread, so tests can run in parallel, in
 * any mix of browsers, locally or on Selenium Grid, without sharing a
 * driver by accident.
 *
 * <pre>{@code
 * WebDriver driver = SolidDriver.builder().browser("firefox").grid("http://grid:4444").start();
 * // ... test ...
 * SolidDriver.quit();
 * }</pre>
 *
 * <p>With TestNG, {@link SolidDriverListener} starts and quits the
 * driver around each test method for you, and {@link BrowserMatrix}
 * runs each test once per browser.</p>
 */
public final class SolidDriver {
    private static final ThreadLocal<WebDriver> DRIVER = new ThreadLocal<>();
    private static final ThreadLocal<DriverConfig> CONFIG = new ThreadLocal<>();

    private SolidDriver() {
    }

    /** @return a builder whose {@code start()} starts a browser for this thread */
    public static DriverConfig.Builder builder() {
        return DriverConfig.builder().fromEnvironment();
    }

    /**
     * Starts a browser for the current thread from the environment's
     * settings (see {@link DriverConfig}).
     *
     * @return the running driver
     */
    public static WebDriver start() {
        return start(DriverConfig.fromEnvironment());
    }

    /**
     * Starts a browser for the current thread. Quits any browser this
     * thread had already started, so a test can never leak a session.
     *
     * @param config what to start
     * @return the running driver
     */
    public static WebDriver start(DriverConfig config) {
        quit();
        WebDriver driver = DriverFactory.create(config);
        DRIVER.set(driver);
        CONFIG.set(config);
        return driver;
    }

    /**
     * Returns this thread's browser.
     *
     * @return the running driver
     * @throws IllegalStateException if this thread has not started one
     */
    public static WebDriver get() {
        WebDriver driver = DRIVER.get();
        if (driver == null) {
            throw new IllegalStateException("No browser started on thread '" + Thread.currentThread().getName()
                    + "'. Call SolidDriver.start() first, or register SolidDriverListener with TestNG.");
        }
        return driver;
    }

    /** @return this thread's browser, if one was started */
    public static Optional<WebDriver> current() {
        return Optional.ofNullable(DRIVER.get());
    }

    /** @return the config of this thread's browser, if one was started */
    public static Optional<DriverConfig> currentConfig() {
        return Optional.ofNullable(CONFIG.get());
    }

    /** Quits this thread's browser, if any, and forgets it. Never throws. */
    public static void quit() {
        WebDriver driver = DRIVER.get();
        DRIVER.remove();
        CONFIG.remove();
        if (driver != null) {
            try {
                driver.quit();
            } catch (RuntimeException e) {
                LoggerUtil.warning("Browser did not quit cleanly: " + e.getMessage());
            }
        }
    }
}
