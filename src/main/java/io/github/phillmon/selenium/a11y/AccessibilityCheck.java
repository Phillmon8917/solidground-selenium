package io.github.phillmon.selenium.a11y;

import io.github.phillmon.selenium.utils.logging.LoggerUtil;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.json.Json;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Scans the current page for accessibility problems with axe-core, the
 * engine behind most accessibility tools, in any browser.
 *
 * <pre>{@code
 * AccessibilityCheck.on(driver)
 *     .withTags("wcag2a", "wcag2aa", "wcag21aa")
 *     .exclude("#third-party-chat")
 *     .run()
 *     .assertNoViolations(Impact.SERIOUS);   // fail on serious and critical only
 * }</pre>
 *
 * <p>axe-core {@value #AXE_VERSION} ships inside this jar (MPL-2.0, see
 * LICENSE-axe-core.txt) and its checksum is verified before it is
 * injected, so the page never loads scripts from a CDN and a tampered
 * copy is refused.</p>
 */
public final class AccessibilityCheck {
    static final String AXE_VERSION = "4.14.1";
    private static final String AXE_RESOURCE = "/io/github/phillmon/selenium/a11y/axe.min.js";
    private static final String AXE_SHA256 = "29348999450cdf2849a8e70b7912fc2da85a849da39c0d0d5394f51d4a9ed95c";
    private static final Json JSON = new Json();
    private static volatile String axeSource;

    private final WebDriver driver;
    private final List<String> tags = new ArrayList<>();
    private final List<String> include = new ArrayList<>();
    private final List<String> exclude = new ArrayList<>();
    private final List<String> disabledRules = new ArrayList<>();
    private Duration timeout = Duration.ofSeconds(60);

    private AccessibilityCheck(WebDriver driver) {
        if (!(driver instanceof JavascriptExecutor)) {
            throw new IllegalArgumentException("Accessibility checks need a driver that can run JavaScript");
        }
        this.driver = driver;
    }

    /** Starts a check on the page the driver has open. */
    public static AccessibilityCheck on(WebDriver driver) {
        return new AccessibilityCheck(driver);
    }

    /** Limits the check to rules with these tags, such as wcag2aa or best-practice. */
    public AccessibilityCheck withTags(String... tags) {
        this.tags.addAll(List.of(tags));
        return this;
    }

    /** Only checks the part of the page matching this CSS selector. */
    public AccessibilityCheck include(String cssSelector) {
        include.add(cssSelector);
        return this;
    }

    /** Skips the part of the page matching this CSS selector, such as a third-party widget. */
    public AccessibilityCheck exclude(String cssSelector) {
        exclude.add(cssSelector);
        return this;
    }

    /** Turns off one axe rule, such as color-contrast, for this check. */
    public AccessibilityCheck disableRule(String ruleId) {
        disabledRules.add(ruleId);
        return this;
    }

    public AccessibilityCheck timeout(Duration timeout) {
        this.timeout = timeout;
        return this;
    }

    /** Runs axe on the page and returns what it found. */
    @SuppressWarnings("unchecked")
    public AccessibilityReport run() {
        JavascriptExecutor js = (JavascriptExecutor) driver;
        Object loaded = js.executeScript("return typeof window.axe !== 'undefined' && !!window.axe.run;");
        if (!Boolean.TRUE.equals(loaded)) {
            js.executeScript(loadAxe());
        }

        Map<String, Object> context = new LinkedHashMap<>();
        if (!include.isEmpty()) {
            context.put("include", include.stream().map(List::of).toList());
        }
        if (!exclude.isEmpty()) {
            context.put("exclude", exclude.stream().map(List::of).toList());
        }
        Map<String, Object> options = new LinkedHashMap<>();
        options.put("resultTypes", List.of("violations", "incomplete"));
        if (!tags.isEmpty()) {
            options.put("runOnly", Map.of("type", "tag", "values", tags));
        }
        if (!disabledRules.isEmpty()) {
            Map<String, Object> rules = new LinkedHashMap<>();
            disabledRules.forEach(r -> rules.put(r, Map.of("enabled", false)));
            options.put("rules", rules);
        }

        Duration previousTimeout = driver.manage().timeouts().getScriptTimeout();
        driver.manage().timeouts().scriptTimeout(timeout);
        String script = "var callback = arguments[arguments.length - 1];"
                + "var context = JSON.parse(arguments[0]); var options = JSON.parse(arguments[1]);"
                + "if (!context.include && !context.exclude) { context = document; }"
                + "window.axe.run(context, options).then("
                + "  function (r) { callback(JSON.stringify({ violations: r.violations, incomplete: r.incomplete, url: r.url })); },"
                + "  function (e) { callback(JSON.stringify({ error: String(e && e.message || e) })); });";
        Object raw;
        try {
            raw = js.executeAsyncScript(script, JSON.toJson(context), JSON.toJson(options));
        } finally {
            driver.manage().timeouts().scriptTimeout(previousTimeout);
        }
        Map<String, Object> result = JSON.toType(String.valueOf(raw), Json.MAP_TYPE);
        if (result.containsKey("error")) {
            throw new IllegalStateException("axe-core failed: " + result.get("error"));
        }
        AccessibilityReport report = new AccessibilityReport(String.valueOf(result.get("url")),
                Violation.listFrom((List<Object>) result.get("violations")),
                Violation.listFrom((List<Object>) result.get("incomplete")));
        LoggerUtil.info("Accessibility check: " + report.summary());
        return report;
    }

    private static String loadAxe() {
        String source = axeSource;
        if (source != null) {
            return source;
        }
        try (InputStream in = AccessibilityCheck.class.getResourceAsStream(AXE_RESOURCE)) {
            if (in == null) {
                throw new IllegalStateException("axe-core is missing from the SolidGround jar");
            }
            byte[] bytes = in.readAllBytes();
            String digest = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
            if (!AXE_SHA256.equals(digest)) {
                throw new IllegalStateException("axe-core in the SolidGround jar failed its checksum and was not run");
            }
            source = new String(bytes, StandardCharsets.UTF_8);
            axeSource = source;
            return source;
        } catch (IOException | NoSuchAlgorithmException e) {
            throw new IllegalStateException("Could not load axe-core", e);
        }
    }
}
