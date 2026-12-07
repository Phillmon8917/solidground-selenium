package io.github.phillmon.selenium.visual;

import java.nio.file.Path;

/**
 * The outcome of a passing visual check.
 *
 * @param name           the baseline name
 * @param changedPercent the percentage of pixels that differed
 * @param changedPixels  how many pixels differed
 * @param baseline       the baseline file compared against
 * @param actual         the saved actual image, if one was written
 * @param diff           the saved diff image, if one was written
 */
public record VisualResult(String name, double changedPercent, long changedPixels,
                           Path baseline, Path actual, Path diff) {
}
