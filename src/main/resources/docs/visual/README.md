# visual: visual regression

```java
VisualCheck.on(driver)
    .mask(By.cssSelector(".timestamp"))
    .tolerance(0.1)
    .matchesBaseline("dashboard");
```

- Baselines go to `src/test/resources/visual-baselines`, named `<name>--<browser>--<width>x<height>.png`.
- A missing baseline is created with a warning. On CI, or with `-Dsolidground.visual.strict=true`, the check fails
  instead.
- `-Dsolidground.visual.update=true` replaces baselines after an intended change.
- Failures write `--actual.png` and `--diff.png` (changed pixels in red) to `target/visual`.
