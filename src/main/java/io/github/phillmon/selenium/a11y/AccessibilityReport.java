package io.github.phillmon.selenium.a11y;

import java.util.List;

/**
 * What an accessibility check found: violations (definite failures) and
 * incomplete results (things axe could not decide and a person should
 * review).
 */
public final class AccessibilityReport {
    private final String url;
    private final List<Violation> violations;
    private final List<Violation> incomplete;

    AccessibilityReport(String url, List<Violation> violations, List<Violation> incomplete) {
        this.url = url;
        this.violations = List.copyOf(violations);
        this.incomplete = List.copyOf(incomplete);
    }

    public String url() {
        return url;
    }

    public List<Violation> violations() {
        return violations;
    }

    /** @return violations at or above the given impact */
    public List<Violation> violations(Impact atLeast) {
        return violations.stream().filter(v -> v.impact().isAtLeast(atLeast)).toList();
    }

    /** @return results axe could not decide, for a person to review */
    public List<Violation> incomplete() {
        return incomplete;
    }

    /** Fails if there is any violation. */
    public AccessibilityReport assertNoViolations() {
        return assertNoViolations(Impact.MINOR);
    }

    /** Fails if there is a violation at or above the given impact. */
    public AccessibilityReport assertNoViolations(Impact atLeast) {
        List<Violation> failing = violations(atLeast);
        if (!failing.isEmpty()) {
            StringBuilder message = new StringBuilder(failing.size() + " accessibility violation(s) at "
                    + atLeast + " or above on " + url + ":");
            failing.forEach(v -> message.append("\n  ").append(v));
            throw new AssertionError(message.toString());
        }
        return this;
    }

    /** @return a one-line summary for logs */
    public String summary() {
        long critical = violations.stream().filter(v -> v.impact() == Impact.CRITICAL).count();
        long serious = violations.stream().filter(v -> v.impact() == Impact.SERIOUS).count();
        return violations.size() + " violation(s) (" + critical + " critical, " + serious + " serious), "
                + incomplete.size() + " to review on " + url;
    }

    @Override
    public String toString() {
        return summary();
    }
}
