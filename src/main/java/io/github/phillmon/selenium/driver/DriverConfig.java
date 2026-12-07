package io.github.phillmon.selenium.driver;

import java.net.URI;
import java.net.URL;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Everything needed to start one browser session, local or on Selenium
 * Grid. Immutable and safe to share between threads; build one with
 * {@link #builder()} or read it from the environment with
 * {@link #fromEnvironment()}.
 *
 * <p>Settings read by {@code fromEnvironment()} (system property first,
 * then environment variable):</p>
 * <ul>
 *   <li>{@code solidground.browser} / {@code SOLIDGROUND_BROWSER}: chrome, edge, firefox, safari</li>
 *   <li>{@code solidground.grid.url} / {@code SOLIDGROUND_GRID_URL}: Grid hub url; local browser if unset</li>
 *   <li>{@code solidground.headless} / {@code SOLIDGROUND_HEADLESS}: true or false (default true on CI)</li>
 *   <li>{@code solidground.browser.version} / {@code SOLIDGROUND_BROWSER_VERSION}</li>
 *   <li>{@code solidground.platform} / {@code SOLIDGROUND_PLATFORM}: e.g. linux, windows, mac</li>
 *   <li>{@code solidground.window} / {@code SOLIDGROUND_WINDOW}: e.g. 1920x1080</li>
 *   <li>{@code solidground.grid.video} / {@code SOLIDGROUND_GRID_VIDEO}: record video on Grid</li>
 * </ul>
 */
public final class DriverConfig {
    private final Browser browser;
    private final URL gridUrl;
    private final boolean headless;
    private final String browserVersion;
    private final String platformName;
    private final boolean bidi;
    private final boolean recordVideoOnGrid;
    private final boolean acceptInsecureCerts;
    private final int windowWidth;
    private final int windowHeight;
    private final Path downloadDirectory;
    private final Duration pageLoadTimeout;
    private final String sessionName;
    private final List<String> arguments;
    private final Map<String, Object> capabilities;

    private DriverConfig(Builder b) {
        this.browser = b.browser;
        this.gridUrl = b.gridUrl;
        this.headless = b.headless;
        this.browserVersion = b.browserVersion;
        this.platformName = b.platformName;
        this.bidi = b.bidi;
        this.recordVideoOnGrid = b.recordVideoOnGrid;
        this.acceptInsecureCerts = b.acceptInsecureCerts;
        this.windowWidth = b.windowWidth;
        this.windowHeight = b.windowHeight;
        this.downloadDirectory = b.downloadDirectory;
        this.pageLoadTimeout = b.pageLoadTimeout;
        this.sessionName = b.sessionName;
        this.arguments = List.copyOf(b.arguments);
        this.capabilities = Collections.unmodifiableMap(new LinkedHashMap<>(b.capabilities));
    }

    /** @return a builder with defaults: Chrome, local, headless on CI, BiDi on */
    public static Builder builder() {
        return new Builder();
    }

    /** @return a config built from system properties and environment variables */
    public static DriverConfig fromEnvironment() {
        return builder().fromEnvironment().build();
    }

    /** @return a builder holding this config's values, to derive a variant */
    public Builder toBuilder() {
        Builder b = new Builder();
        b.browser = browser;
        b.gridUrl = gridUrl;
        b.headless = headless;
        b.browserVersion = browserVersion;
        b.platformName = platformName;
        b.bidi = bidi;
        b.recordVideoOnGrid = recordVideoOnGrid;
        b.acceptInsecureCerts = acceptInsecureCerts;
        b.windowWidth = windowWidth;
        b.windowHeight = windowHeight;
        b.downloadDirectory = downloadDirectory;
        b.pageLoadTimeout = pageLoadTimeout;
        b.sessionName = sessionName;
        b.arguments.addAll(arguments);
        b.capabilities.putAll(capabilities);
        return b;
    }

    public Browser getBrowser() { return browser; }
    public Optional<URL> getGridUrl() { return Optional.ofNullable(gridUrl); }
    public boolean isRemote() { return gridUrl != null; }
    public boolean isHeadless() { return headless; }
    public Optional<String> getBrowserVersion() { return Optional.ofNullable(browserVersion); }
    public Optional<String> getPlatformName() { return Optional.ofNullable(platformName); }
    public boolean isBidi() { return bidi; }
    public boolean isRecordVideoOnGrid() { return recordVideoOnGrid; }
    public boolean isAcceptInsecureCerts() { return acceptInsecureCerts; }
    public int getWindowWidth() { return windowWidth; }
    public int getWindowHeight() { return windowHeight; }
    public Optional<Path> getDownloadDirectory() { return Optional.ofNullable(downloadDirectory); }
    public Duration getPageLoadTimeout() { return pageLoadTimeout; }
    public Optional<String> getSessionName() { return Optional.ofNullable(sessionName); }
    public List<String> getArguments() { return arguments; }
    public Map<String, Object> getCapabilities() { return capabilities; }

    @Override
    public String toString() {
        return browser + (browserVersion != null ? " " + browserVersion : "")
                + (isRemote() ? " on Grid " + gridUrl.getHost() : " locally")
                + (headless ? " (headless)" : "");
    }

    /** Fluent builder for {@link DriverConfig}. */
    public static final class Builder {
        private Browser browser = Browser.CHROME;
        private URL gridUrl;
        private boolean headless = isCi();
        private String browserVersion;
        private String platformName;
        private boolean bidi = true;
        private boolean recordVideoOnGrid;
        private boolean acceptInsecureCerts;
        private int windowWidth = 1920;
        private int windowHeight = 1080;
        private Path downloadDirectory;
        private Duration pageLoadTimeout = Duration.ofSeconds(60);
        private String sessionName;
        private final List<String> arguments = new ArrayList<>();
        private final Map<String, Object> capabilities = new LinkedHashMap<>();

        private Builder() {
        }

        public Builder browser(Browser browser) {
            if (browser == null) {
                throw new IllegalArgumentException("browser must not be null");
            }
            this.browser = browser;
            return this;
        }

        public Builder browser(String browser) {
            return browser(Browser.from(browser));
        }

        /** Runs on Selenium Grid at the given hub url instead of locally. */
        public Builder grid(String gridUrl) {
            this.gridUrl = gridUrl == null || gridUrl.isBlank() ? null : toUrl(gridUrl);
            return this;
        }

        public Builder headless(boolean headless) {
            this.headless = headless;
            return this;
        }

        public Builder browserVersion(String version) {
            this.browserVersion = version;
            return this;
        }

        public Builder platform(String platformName) {
            this.platformName = platformName;
            return this;
        }

        /** Turns WebDriver BiDi on or off; on by default for cross-browser network capture. */
        public Builder bidi(boolean bidi) {
            this.bidi = bidi;
            return this;
        }

        /** Asks Selenium Grid to record a video of the session (any browser). */
        public Builder recordVideoOnGrid(boolean record) {
            this.recordVideoOnGrid = record;
            return this;
        }

        /** Accepts self-signed certificates. Only for test environments you control. */
        public Builder acceptInsecureCerts(boolean accept) {
            this.acceptInsecureCerts = accept;
            return this;
        }

        public Builder windowSize(int width, int height) {
            if (width <= 0 || height <= 0) {
                throw new IllegalArgumentException("window size must be positive");
            }
            this.windowWidth = width;
            this.windowHeight = height;
            return this;
        }

        public Builder downloadDirectory(Path directory) {
            this.downloadDirectory = directory;
            return this;
        }

        public Builder pageLoadTimeout(Duration timeout) {
            this.pageLoadTimeout = timeout;
            return this;
        }

        /** Names the session on Grid, so it is easy to find in the Grid UI. */
        public Builder sessionName(String name) {
            this.sessionName = name;
            return this;
        }

        /** Adds a raw browser argument, such as --lang=en-ZA. */
        public Builder argument(String argument) {
            this.arguments.add(argument);
            return this;
        }

        /** Adds a raw capability, including vendor ones such as sauce:options. */
        public Builder capability(String name, Object value) {
            this.capabilities.put(name, value);
            return this;
        }

        /** Reads every supported setting from system properties and environment variables. */
        public Builder fromEnvironment() {
            setting("solidground.browser").ifPresent(this::browser);
            setting("solidground.grid.url").ifPresent(this::grid);
            setting("solidground.headless").ifPresent(v -> headless(Boolean.parseBoolean(v)));
            setting("solidground.browser.version").ifPresent(this::browserVersion);
            setting("solidground.platform").ifPresent(this::platform);
            setting("solidground.grid.video").ifPresent(v -> recordVideoOnGrid(Boolean.parseBoolean(v)));
            setting("solidground.bidi").ifPresent(v -> bidi(Boolean.parseBoolean(v)));
            setting("solidground.window").ifPresent(v -> {
                String[] parts = v.toLowerCase(java.util.Locale.ROOT).split("x");
                if (parts.length != 2) {
                    throw new IllegalArgumentException("solidground.window must look like 1920x1080, not '" + v + "'");
                }
                windowSize(Integer.parseInt(parts[0].trim()), Integer.parseInt(parts[1].trim()));
            });
            return this;
        }

        public DriverConfig build() {
            return new DriverConfig(this);
        }

        /** Builds this config and starts a browser for the current thread. */
        public org.openqa.selenium.WebDriver start() {
            return SolidDriver.start(build());
        }

        private static URL toUrl(String value) {
            try {
                URI uri = URI.create(value.trim());
                if (uri.getScheme() == null || !(uri.getScheme().equals("http") || uri.getScheme().equals("https"))) {
                    throw new IllegalArgumentException("Grid url must start with http:// or https://");
                }
                return uri.toURL();
            } catch (java.net.MalformedURLException | IllegalArgumentException e) {
                throw new IllegalArgumentException("Invalid Grid url '" + value + "': " + e.getMessage(), e);
            }
        }
    }

    static Optional<String> setting(String property) {
        String value = System.getProperty(property);
        if (value == null || value.isBlank()) {
            value = System.getenv(property.toUpperCase(java.util.Locale.ROOT).replace('.', '_'));
        }
        return value == null || value.isBlank() ? Optional.empty() : Optional.of(value.trim());
    }

    static boolean isCi() {
        return System.getenv("CI") != null || System.getenv("GITHUB_ACTIONS") != null
                || System.getenv("JENKINS_URL") != null || System.getenv("TF_BUILD") != null;
    }
}
