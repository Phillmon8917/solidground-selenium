# Changelog

## 2.0.0

### Added
- **Parallel and Grid runs.** `SolidDriver` (one browser per thread), `DriverConfig` (local or Grid, headless,
  window, downloads, Grid video and session names, configured by `-D` flags or environment variables),
  `DriverFactory`, `BrowserMatrix` (one run per browser, in parallel), `SolidDriverListener` and `@SolidBrowser`.
- **Cross-browser network validation.** Chrome DevTools, WebDriver BiDi and an in-page recorder, chosen
  automatically per browser.
- **REST testing.** `Api.given().when().then()`, `JsonPath`, browser-session reuse limited to the same origin.
- **JDBC.** `Database` with queries, SQL files, batches, stored procedures and functions, transactions,
  `rollbackAfter` and `await`.
- **Assertions.** `Expect`, `Expect.soft()` and `Matchers`.
- **Visual regression.** `VisualCheck`.
- **Accessibility.** `AccessibilityCheck` with bundled, checksum-verified axe-core 4.14.1.
- `CdpCompat`, which keeps DevTools calls working across Selenium versions.
- CI on JDK 17 and 21, real-browser jobs for Chrome, Firefox and Edge, a Grid job, OWASP Dependency-Check, CodeQL
  and Dependabot. `mvn -Psecurity verify` runs the scan locally.

### Changed
- Apache POI, PDFBox, Allure and Monte Media are optional dependencies, checked at run time with a clear message.
- Document readers are created on first use (`modulars.reader.pdfActions()` and the other readers).
- `EnvLoader` precedence: system property, then environment variable, then `.env`.
- `VideoRecorder` works with any Chromium driver, including Edge and Grid nodes.
- PDFBox 3.0.8 and current Maven plugins. Selenium 4.51.0 is the version built and tested against; 4.30 and newer
  are supported.

### Security
- Saved web storage is only restored on the origin it was captured from.
- Download cookies are limited to the same scheme, host and port, and respect Secure, path and expiry.
- Downloads are streamed to disk with a size limit, and files are private to their owner from creation.
- Password and one-time-code inputs are masked in logs. Query strings and response bodies are kept out of logs by
  default.
- The fault cache holds exceptions weakly, so long runs no longer leak memory.
- Logins for one profile wait their turn without blocking other profiles.
- `.env` files are ignored by git.

## 1.1.0
- Previous release.
