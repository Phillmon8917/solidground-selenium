package io.github.phillmon.selenium.visual;

import io.github.phillmon.selenium.utils.logging.LoggerUtil;
import org.openqa.selenium.By;
import org.openqa.selenium.Capabilities;
import org.openqa.selenium.HasCapabilities;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.OutputType;
import org.openqa.selenium.TakesScreenshot;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Compares the page, or one element, against a saved baseline image and
 * fails when they differ by more than a tolerance. Works in every
 * browser; baselines are kept per browser and window size, since each
 * browser renders fonts slightly differently.
 *
 * <pre>{@code
 * VisualCheck.on(driver)
 *     .mask(By.cssSelector(".live-clock"))   // hide content that changes every run
 *     .tolerance(0.2)                        // allow 0.2% of pixels to differ
 *     .matchesBaseline("checkout", By.id("summary"));
 * }</pre>
 *
 * <p>A missing baseline is saved from the current screenshot and the
 * check passes with a warning, or fails on CI and when
 * {@code solidground.visual.strict=true}, so baselines are always
 * reviewed and committed deliberately. Set
 * {@code solidground.visual.update=true} to replace baselines after an
 * intended design change. Failed checks write the actual image and a
 * diff (changed pixels in red) to the output directory.</p>
 */
public final class VisualCheck {
    private static final Pattern SAFE_NAME = Pattern.compile("[A-Za-z0-9._-]{1,120}");
    private static final String FREEZE_ID = "__solidground_visual_freeze";

    private final WebDriver driver;
    private Path baselineDirectory = Path.of("src", "test", "resources", "visual-baselines");
    private Path outputDirectory = Path.of("target", "visual");
    private double tolerancePercent = 0.0;
    private int pixelThreshold = 16;
    private final List<By> masks = new ArrayList<>();
    private boolean freezeAnimations = true;

    private VisualCheck(WebDriver driver) {
        if (!(driver instanceof TakesScreenshot)) {
            throw new IllegalArgumentException("Visual checks need a driver that can take screenshots");
        }
        this.driver = driver;
    }

    public static VisualCheck on(WebDriver driver) {
        return new VisualCheck(driver);
    }

    /** Where baselines are read from and saved to; commit this folder. */
    public VisualCheck baselineDirectory(Path directory) {
        this.baselineDirectory = directory;
        return this;
    }

    /** Where actual and diff images of failed checks are written. */
    public VisualCheck outputDirectory(Path directory) {
        this.outputDirectory = directory;
        return this;
    }

    /** Percentage of pixels (0 to 100) allowed to differ. Default 0. */
    public VisualCheck tolerance(double percent) {
        if (percent < 0 || percent > 100) {
            throw new IllegalArgumentException("tolerance must be between 0 and 100");
        }
        this.tolerancePercent = percent;
        return this;
    }

    /** How far (0 to 255) a colour channel may move before a pixel counts as changed. Default 16, which ignores anti-aliasing. */
    public VisualCheck pixelThreshold(int threshold) {
        if (threshold < 0 || threshold > 255) {
            throw new IllegalArgumentException("pixelThreshold must be between 0 and 255");
        }
        this.pixelThreshold = threshold;
        return this;
    }

    /** Hides matching elements during the screenshot, for content that changes every run. */
    public VisualCheck mask(By locator) {
        masks.add(locator);
        return this;
    }

    /** Whether to pause CSS animations, transitions and the text caret during the screenshot. Default on. */
    public VisualCheck freezeAnimations(boolean freeze) {
        this.freezeAnimations = freeze;
        return this;
    }

    /** Compares the visible part of the page with the baseline of this name. */
    public VisualResult matchesBaseline(String name) {
        return compare(name, null);
    }

    /** Compares one element with the baseline of this name. */
    public VisualResult matchesBaseline(String name, By element) {
        return compare(name, element);
    }

    private VisualResult compare(String name, By element) {
        if (name == null || !SAFE_NAME.matcher(name).matches()) {
            throw new IllegalArgumentException("Baseline name must be 1-120 letters, digits, '.', '_' or '-': " + name);
        }
        String fileName = name + "--" + variant() + ".png";
        Path baselineFile = baselineDirectory.resolve(fileName);
        BufferedImage actual = capture(element);

        boolean update = Boolean.parseBoolean(System.getProperty("solidground.visual.update", "false"));
        try {
            if (update || !Files.exists(baselineFile)) {
                boolean strict = Boolean.parseBoolean(System.getProperty("solidground.visual.strict",
                        String.valueOf(System.getenv("CI") != null)));
                if (!update && strict) {
                    Path written = write(outputDirectory.resolve(fileName), actual);
                    throw new AssertionError("No visual baseline " + baselineFile + ". The current screenshot was saved to "
                            + written + "; review it and commit it as the baseline.");
                }
                write(baselineFile, actual);
                LoggerUtil.warning((update ? "Updated" : "Created") + " visual baseline " + baselineFile);
                return new VisualResult(name, 0, 0, baselineFile, null, null);
            }

            BufferedImage expected = ImageIO.read(baselineFile.toFile());
            if (expected == null) {
                throw new AssertionError("Baseline " + baselineFile + " is not a readable PNG");
            }
            if (expected.getWidth() != actual.getWidth() || expected.getHeight() != actual.getHeight()) {
                Path actualFile = write(outputDirectory.resolve(name + "--" + variant() + "--actual.png"), actual);
                throw new AssertionError("Visual size changed for '" + name + "': baseline " + expected.getWidth() + "x"
                        + expected.getHeight() + ", now " + actual.getWidth() + "x" + actual.getHeight()
                        + ". Actual image: " + actualFile);
            }

            BufferedImage diff = new BufferedImage(actual.getWidth(), actual.getHeight(), BufferedImage.TYPE_INT_ARGB);
            long changed = 0;
            for (int y = 0; y < actual.getHeight(); y++) {
                for (int x = 0; x < actual.getWidth(); x++) {
                    int a = actual.getRGB(x, y);
                    int e = expected.getRGB(x, y);
                    if (differs(a, e)) {
                        changed++;
                        diff.setRGB(x, y, 0xFFFF0000);
                    } else {
                        diff.setRGB(x, y, fade(e));
                    }
                }
            }
            long total = (long) actual.getWidth() * actual.getHeight();
            double percent = total == 0 ? 0 : changed * 100.0 / total;
            if (percent > tolerancePercent) {
                Path actualFile = write(outputDirectory.resolve(name + "--" + variant() + "--actual.png"), actual);
                Path diffFile = write(outputDirectory.resolve(name + "--" + variant() + "--diff.png"), diff);
                throw new AssertionError(String.format(Locale.ROOT,
                        "Visual difference for '%s': %.3f%% of pixels changed (%d), tolerance %.3f%%. Actual: %s, diff: %s",
                        name, percent, changed, tolerancePercent, actualFile, diffFile));
            }
            LoggerUtil.info(String.format(Locale.ROOT, "Visual check '%s' passed: %.3f%% changed", name, percent));
            return new VisualResult(name, percent, changed, baselineFile, null, null);
        } catch (IOException e) {
            throw new IllegalStateException("Visual check '" + name + "' could not read or write images", e);
        }
    }

    private boolean differs(int a, int b) {
        int dr = Math.abs(((a >> 16) & 0xFF) - ((b >> 16) & 0xFF));
        int dg = Math.abs(((a >> 8) & 0xFF) - ((b >> 8) & 0xFF));
        int db = Math.abs((a & 0xFF) - (b & 0xFF));
        int da = Math.abs(((a >>> 24) & 0xFF) - ((b >>> 24) & 0xFF));
        return Math.max(Math.max(dr, dg), Math.max(db, da)) > pixelThreshold;
    }

    private static int fade(int rgb) {
        int gray = (((rgb >> 16) & 0xFF) + ((rgb >> 8) & 0xFF) + (rgb & 0xFF)) / 3;
        int light = 200 + gray * 55 / 255;
        return 0xFF000000 | (light << 16) | (light << 8) | light;
    }

    private BufferedImage capture(By element) {
        JavascriptExecutor js = driver instanceof JavascriptExecutor executor ? executor : null;
        List<WebElement> hidden = new ArrayList<>();
        List<String> previous = new ArrayList<>();
        try {
            if (js != null && freezeAnimations) {
                js.executeScript("if (!document.getElementById(arguments[0])) {"
                        + "var s = document.createElement('style'); s.id = arguments[0];"
                        + "s.textContent = '*,*::before,*::after{animation:none!important;transition:none!important;caret-color:transparent!important}';"
                        + "document.head.appendChild(s);}", FREEZE_ID);
            }
            if (js != null) {
                for (By mask : masks) {
                    for (WebElement e : driver.findElements(mask)) {
                        Object old = js.executeScript("var v = arguments[0].style.visibility;"
                                + "arguments[0].style.visibility = 'hidden'; return v;", e);
                        hidden.add(e);
                        previous.add(old == null ? "" : old.toString());
                    }
                }
            }
            byte[] png = element == null
                    ? ((TakesScreenshot) driver).getScreenshotAs(OutputType.BYTES)
                    : driver.findElement(element).getScreenshotAs(OutputType.BYTES);
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(png));
            if (image == null) {
                throw new IllegalStateException("The browser returned a screenshot that is not a PNG");
            }
            return image;
        } catch (IOException e) {
            throw new IllegalStateException("Could not decode the screenshot", e);
        } finally {
            if (js != null) {
                for (int i = 0; i < hidden.size(); i++) {
                    try {
                        js.executeScript("arguments[0].style.visibility = arguments[1];", hidden.get(i), previous.get(i));
                    } catch (RuntimeException ignored) {
                        // the element may be gone
                    }
                }
                if (freezeAnimations) {
                    try {
                        js.executeScript("var s = document.getElementById(arguments[0]); if (s) s.remove();", FREEZE_ID);
                    } catch (RuntimeException ignored) {
                        // page may have navigated
                    }
                }
            }
        }
    }

    private String variant() {
        String browser = "browser";
        if (driver instanceof HasCapabilities withCaps) {
            Capabilities caps = withCaps.getCapabilities();
            if (caps.getBrowserName() != null && !caps.getBrowserName().isBlank()) {
                browser = caps.getBrowserName().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
            }
        }
        org.openqa.selenium.Dimension size = driver.manage().window().getSize();
        return browser + "--" + size.getWidth() + "x" + size.getHeight();
    }

    private static Path write(Path file, BufferedImage image) throws IOException {
        Path parent = file.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        ImageIO.write(image, "png", file.toFile());
        return file;
    }
}
