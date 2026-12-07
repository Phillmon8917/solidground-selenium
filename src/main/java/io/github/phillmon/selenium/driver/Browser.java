package io.github.phillmon.selenium.driver;

import java.util.Locale;

/** The browsers SolidGround can start, locally or on a Selenium Grid. */
public enum Browser {
    CHROME("chrome"),
    EDGE("MicrosoftEdge"),
    FIREFOX("firefox"),
    SAFARI("safari");

    private final String webDriverName;

    Browser(String webDriverName) {
        this.webDriverName = webDriverName;
    }

    /** @return the W3C browserName capability value, as Selenium Grid expects it */
    public String webDriverName() {
        return webDriverName;
    }

    /** @return whether this browser speaks Chrome DevTools */
    public boolean isChromium() {
        return this == CHROME || this == EDGE;
    }

    /**
     * Parses a browser name, accepting common spellings such as
     * "Chrome", "msedge", "MicrosoftEdge", "ff" or "Safari".
     *
     * @param name the browser name
     * @return the matching browser
     */
    public static Browser from(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("browser name must not be blank");
        }
        String n = name.trim().toLowerCase(Locale.ROOT).replace(" ", "");
        return switch (n) {
            case "chrome", "googlechrome", "chromium" -> CHROME;
            case "edge", "msedge", "microsoftedge" -> EDGE;
            case "firefox", "ff", "mozilla" -> FIREFOX;
            case "safari", "webkit" -> SAFARI;
            default -> throw new IllegalArgumentException("Unknown browser '" + name
                    + "'. Use chrome, edge, firefox or safari.");
        };
    }
}
