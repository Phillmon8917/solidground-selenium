# SolidGround Selenium

Flake-resistant Selenium for Java. Page actions, network validation, REST,
JDBC, visual and accessibility checks in one library. It runs in Chrome,
Edge, Firefox and Safari, locally or on Selenium Grid, and in parallel.

```java
@Listeners(SolidDriverListener.class)
public class CheckoutTest {

    @Test(dataProvider = "browsers", dataProviderClass = BrowserMatrix.class)
    public void customerCanPay(Browser browser) {
        CheckoutPage checkout = new CheckoutPage(SolidDriver.get());
        checkout.payWithSavedCard();                                    // UI, with network validation

        Database.fromEnv("APP_DB")                                      // database
            .await("select status from orders where customer = ?", "ayanda")
            .until(r -> "PAID".equals(r.single().getString("status")));

        Api.given().baseUri(appUrl).cookiesFrom(SolidDriver.get())      // API, reusing the browser login
            .get("/api/orders/latest")
            .then().statusCode(200).body("status", Matchers.equalTo("PAID"));

        AccessibilityCheck.on(SolidDriver.get()).withTags("wcag2aa").run()
            .assertNoViolations(Impact.SERIOUS);                        // accessibility
        VisualCheck.on(SolidDriver.get()).matchesBaseline("receipt");   // visual regression
    }
}
```

## What's inside

| Area | What you get |
| --- | --- |
| **Page objects** | `BasePage` gives every page `modulars.*`: element, browser, calendar, dropdown, iframe, keyboard, loading, mouse, network, reader, toggle, wait and assertion actions, plus `api()`, `visual()` and `accessibility()`. |
| **Parallel and Grid** | `SolidDriver` keeps one browser per thread. `DriverConfig` covers local or Grid, headless, window size, downloads, Grid video and session names. `BrowserMatrix` runs a test once per browser, in parallel. |
| **Network validation** | Checks that a click really sent the right request and got the right status and body. Works in every browser: Chrome DevTools for Chrome and Edge, WebDriver BiDi for Firefox, an in-page recorder for Safari. |
| **REST** | `Api.given().when().then()` with JSON paths, matchers, soft checks, path, query and form params, bearer and basic auth, and reuse of the browser session. No extra dependencies. |
| **JDBC** | Parameter-bound queries, SQL files, batches, stored procedures and functions (OUT and IN/OUT parameters, multiple result sets), transactions, `rollbackAfter`, and `await(...).until(...)` for data written in the background. |
| **Assertions** | `Expect.that(...)` with readable messages, `Expect.soft()` to collect failures, and `Matchers` shared by every module. |
| **Visual** | Baselines per browser and window size, masks for changing content, frozen animations, tolerances and diff images. |
| **Accessibility** | axe-core 4.14 bundled and checksum-verified, with WCAG tag filters, include and exclude, and impact thresholds. |
| **Documents** | Read Excel, PDF, text and Word files from a URL, a new tab or disk, reusing the session safely. |
| **Reliability** | `SafeStep` and `FaultReporter`, shared login state across sessions, CI-aware timeouts, video on failure, and per-thread logs. |

## Installation

```xml
<dependency>
    <groupId>io.github.phillmon8917</groupId>
    <artifactId>solidground-selenium</artifactId>
    <version>2.0.0</version>
</dependency>
<!-- Your own Selenium version: SolidGround supports 4.30 and newer. -->
<dependency>
    <groupId>org.seleniumhq.selenium</groupId>
    <artifactId>selenium-java</artifactId>
    <version>4.51.0</version>
</dependency>
```

Requires Java 17 or newer.

### Using your own versions

SolidGround never forces a library version on you:

- **Selenium is `provided`.** Your project's Selenium is the one that runs. Chrome DevTools calls adapt to the
  method signatures of your Selenium version. If a protocol is missing, network capture falls back from DevTools
  to BiDi to the in-page recorder instead of failing.
- **Heavy libraries are optional.** Add only what you use, at the version you want:

  | Feature | Add |
  | --- | --- |
  | Excel and Word reading | `org.apache.poi:poi-ooxml` |
  | PDF reading | `org.apache.pdfbox:pdfbox` (3.x) |
  | Allure attachments | `io.qameta.allure:allure-testng` |
  | Video recording | `ch.randelshofer:org.monte.media` |
  | JDBC | your database's JDBC driver |

  If you use a feature without its library, the error names the exact dependency to add.

## Running on Selenium Grid and in parallel

Configure with `-D` flags or environment variables. Nothing changes in the code:

| Setting | Example |
| --- | --- |
| `solidground.browser` / `SOLIDGROUND_BROWSER` | `firefox` |
| `solidground.browsers` / `SOLIDGROUND_BROWSERS` | `chrome,firefox,edge` (for `BrowserMatrix`) |
| `solidground.grid.url` / `SOLIDGROUND_GRID_URL` | `http://grid:4444` |
| `solidground.headless` | `true` (default on CI) |
| `solidground.browser.version`, `solidground.platform` | `stable`, `linux` |
| `solidground.window` | `1920x1080` |
| `solidground.grid.video` | `true` |

```bash
mvn test -Dsolidground.grid.url=http://grid:4444 -Dsolidground.browsers=chrome,firefox,edge -Ddataproviderthreadcount=6
```

`SolidDriverListener` starts and quits a browser around each test method, on that test's own thread. It only does
this for classes that declare it in `@Listeners`, or for classes and methods marked `@SolidBrowser`, so unit tests
in the same run never start a browser.

## Security

SolidGround is built to be safe by default:

- Secrets stay out of logs. Password and one-time-code fields are masked, and so are auth, cookie and API-key
  headers. Query strings are redacted, and response bodies are only logged if you opt in
  (`solidground.network.logBodies`, `solidground.api.logBodies`).
- Browser sessions don't leak. Cookies and saved logins are only reused on the exact origin (scheme, host and
  port) they came from. Secure cookies never go over http, and API redirects drop credentials when the origin
  changes.
- SQL values are always bound as parameters. Procedure names and SQL file paths are validated.
- Downloads and responses have size limits. Downloaded files are private to their owner from the moment they're
  created.
- No scripts load from a CDN. axe-core ships in the jar and its checksum is verified before it runs.
- CI runs OWASP Dependency-Check, CodeQL and Dependabot. Run the scan yourself with `mvn -Psecurity verify`.

To report a vulnerability, see [SECURITY.md](SECURITY.md).

## Upgrading from 1.x

See [MIGRATION.md](MIGRATION.md). Most suites only need to add the optional libraries they use, and switch reader
fields to method calls (`modulars.reader.pdfActions()`).

## Documentation

Reference docs for every class are under [src/main/resources/docs](src/main/resources/docs/README.md). The
changelog is [CHANGELOG.md](CHANGELOG.md).

## Building

```bash
mvn verify                                   # unit tests, no browser needed
mvn test -Dgroups=browser                    # real-browser tests (Chrome by default)
mvn test -Dgroups=browser -Dsolidground.browser=firefox
mvn -Psecurity verify                        # dependency vulnerability scan
```

## License

MIT. See [LICENSE](LICENSE). The bundled axe-core is MPL-2.0; see
`src/main/resources/io/github/phillmon/selenium/a11y/LICENSE-axe-core.txt`.
