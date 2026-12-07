# a11y: accessibility checks

```java
AccessibilityCheck.on(driver)
    .withTags("wcag2a", "wcag2aa", "wcag21aa")
    .exclude("#chat-widget")
    .disableRule("color-contrast")
    .run()
    .assertNoViolations(Impact.SERIOUS);
```

`AccessibilityReport` gives `violations()`, `violations(Impact)`, `incomplete()` (for manual review) and
`summary()`. axe-core 4.14.1 ships inside the jar under MPL-2.0. Its SHA-256 is checked before every injection, and
nothing is fetched from the network.
