package io.github.phillmon.selenium.driver;

import io.github.phillmon.selenium.utils.logging.LoggerUtil;
import org.openqa.selenium.Dimension;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.chromium.ChromiumOptions;
import org.openqa.selenium.edge.EdgeDriver;
import org.openqa.selenium.edge.EdgeOptions;
import org.openqa.selenium.firefox.FirefoxDriver;
import org.openqa.selenium.firefox.FirefoxOptions;
import org.openqa.selenium.remote.AbstractDriverOptions;
import org.openqa.selenium.remote.Augmenter;
import org.openqa.selenium.remote.RemoteWebDriver;
import org.openqa.selenium.safari.SafariDriver;
import org.openqa.selenium.safari.SafariOptions;

import java.util.HashMap;
import java.util.Map;

/**
 * Turns a {@link DriverConfig} into a running browser. Local browsers are
 * resolved by Selenium Manager, so no driver binaries need installing;
 * remote sessions go to Selenium Grid (or any W3C-compatible cloud grid).
 * Use {@link SolidDriver} for one driver per thread; use this class
 * directly when you manage the driver's lifetime yourself.
 */
public final class DriverFactory {
    private DriverFactory() {
    }

    /**
     * Starts a browser for the given config.
     *
     * @param config what to start
     * @return the running driver; the caller must quit it
     */
    public static WebDriver create(DriverConfig config) {
        AbstractDriverOptions<?> options = options(config);
        WebDriver driver;
        if (config.isRemote()) {
            driver = new Augmenter().augment(new RemoteWebDriver(config.getGridUrl().orElseThrow(), options));
        } else {
            driver = switch (config.getBrowser()) {
                case CHROME -> new ChromeDriver((ChromeOptions) options);
                case EDGE -> new EdgeDriver((EdgeOptions) options);
                case FIREFOX -> new FirefoxDriver((FirefoxOptions) options);
                case SAFARI -> new SafariDriver((SafariOptions) options);
            };
        }
        if (!(config.isHeadless() && config.getBrowser().isChromium())) {
            // headless Chromium takes its size from --window-size; others are sized here
            try {
                driver.manage().window().setSize(new Dimension(config.getWindowWidth(), config.getWindowHeight()));
            } catch (RuntimeException e) {
                LoggerUtil.warning("Could not set the window size: " + e.getMessage());
            }
        }
        LoggerUtil.info("Started " + config);
        return driver;
    }

    /**
     * Builds the browser options for a config without starting anything,
     * for callers that want to adjust them further.
     *
     * @param config what to describe
     * @return the browser-specific options
     */
    public static AbstractDriverOptions<?> options(DriverConfig config) {
        AbstractDriverOptions<?> options = switch (config.getBrowser()) {
            case CHROME -> chromium(new ChromeOptions(), config);
            case EDGE -> chromium(new EdgeOptions(), config);
            case FIREFOX -> firefox(config);
            case SAFARI -> safari(config);
        };
        config.getBrowserVersion().ifPresent(options::setBrowserVersion);
        config.getPlatformName().ifPresent(options::setPlatformName);
        options.setAcceptInsecureCerts(config.isAcceptInsecureCerts());
        options.setPageLoadTimeout(config.getPageLoadTimeout());
        if (config.isBidi() && config.getBrowser() != Browser.SAFARI) {
            options.setCapability("webSocketUrl", true);
        }
        if (config.isRemote()) {
            if (config.isRecordVideoOnGrid()) {
                options.setCapability("se:recordVideo", true);
            }
            config.getSessionName().ifPresent(name -> options.setCapability("se:name", name));
            if (config.getDownloadDirectory().isPresent()) {
                options.setCapability("se:downloadsEnabled", true);
            }
        }
        config.getCapabilities().forEach(options::setCapability);
        return options;
    }

    private static <T extends ChromiumOptions<T>> T chromium(T options, DriverConfig config) {
        if (config.isHeadless()) {
            options.addArguments("--headless=new",
                    "--window-size=" + config.getWindowWidth() + "," + config.getWindowHeight());
        }
        options.addArguments("--disable-search-engine-choice-screen", "--no-first-run");
        if (!config.isRemote() && runningAsRootOnLinux()) {
            // Chromium refuses to start its sandbox as root, which is normal in Docker and CI images
            LoggerUtil.warning("Running as root: starting Chromium without its sandbox. Run tests as a normal user "
                    + "to keep the sandbox on.");
            options.addArguments("--no-sandbox");
        }
        if (DriverConfig.isCi() && !config.isRemote()) {
            // containers often have a tiny /dev/shm, which crashes Chromium
            options.addArguments("--disable-dev-shm-usage");
        }
        options.addArguments(config.getArguments());
        if (!config.isRemote()) {
            config.getDownloadDirectory().ifPresent(dir -> {
                Map<String, Object> prefs = new HashMap<>();
                prefs.put("download.default_directory", dir.toAbsolutePath().toString());
                prefs.put("download.prompt_for_download", false);
                prefs.put("plugins.always_open_pdf_externally", true);
                options.setExperimentalOption("prefs", prefs);
            });
        }
        return options;
    }

    private static FirefoxOptions firefox(DriverConfig config) {
        FirefoxOptions options = new FirefoxOptions();
        if (config.isHeadless()) {
            options.addArguments("-headless");
        }
        options.addArguments(config.getArguments());
        if (!config.isRemote()) {
            config.getDownloadDirectory().ifPresent(dir -> {
                options.addPreference("browser.download.folderList", 2);
                options.addPreference("browser.download.dir", dir.toAbsolutePath().toString());
                options.addPreference("browser.download.useDownloadDir", true);
                options.addPreference("pdfjs.disabled", true);
            });
        }
        return options;
    }

    private static SafariOptions safari(DriverConfig config) {
        if (config.isHeadless()) {
            LoggerUtil.warning("Safari has no headless mode; starting it with a visible window");
        }
        return new SafariOptions();
    }

    private static boolean runningAsRootOnLinux() {
        return System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("linux")
                && "root".equals(System.getProperty("user.name"));
    }
}
