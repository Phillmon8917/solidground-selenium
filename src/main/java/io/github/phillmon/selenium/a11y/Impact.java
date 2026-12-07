package io.github.phillmon.selenium.a11y;

import java.util.Locale;

/** How badly an accessibility problem affects users, as axe-core rates it, from least to most severe. */
public enum Impact {
    MINOR, MODERATE, SERIOUS, CRITICAL;

    static Impact from(Object value) {
        if (value == null) {
            return MINOR;
        }
        try {
            return valueOf(value.toString().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return MINOR;
        }
    }

    /** @return whether this impact is at least as severe as the other */
    public boolean isAtLeast(Impact other) {
        return compareTo(other) >= 0;
    }
}
