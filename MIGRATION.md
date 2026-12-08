# Migrating from 1.x to 2.0

Most suites upgrade in a few minutes. Work through the steps that apply to you.

## 1. Add the optional libraries you use

In 2.0, Apache POI, PDFBox, Allure and Monte Media are optional, so they no longer arrive automatically. Add the
ones your tests use:

```xml
<!-- only if you read Excel or Word files -->
<dependency>
    <groupId>org.apache.poi</groupId>
    <artifactId>poi-ooxml</artifactId>
    <version>5.5.1</version>
</dependency>
<!-- only if you read PDFs -->
<dependency>
    <groupId>org.apache.pdfbox</groupId>
    <artifactId>pdfbox</artifactId>
    <version>3.0.8</version>
</dependency>
<!-- only if you use Allure reports -->
<dependency>
    <groupId>io.qameta.allure</groupId>
    <artifactId>allure-testng</artifactId>
    <version>2.35.3</version>
</dependency>
<!-- only if you record video -->
<dependency>
    <groupId>ch.randelshofer</groupId>
    <artifactId>org.monte.media</artifactId>
    <version>17.2.1</version>
</dependency>
```

If you miss one, the error message names it.

## 2. Reader fields became methods

Readers are now created on first use, so a missing library only matters if you call that reader.

| 1.x | 2.0 |
| --- | --- |
| `modulars.reader.excelActions` | `modulars.reader.excelActions()` |
| `modulars.reader.pdfActions` | `modulars.reader.pdfActions()` |
| `modulars.reader.textActions` | `modulars.reader.textActions()` |
| `modulars.reader.wordActions` | `modulars.reader.wordActions()` |

## 3. Environment values: the most specific source now wins

`EnvLoader.get` used to prefer the `.env` file over real environment variables. The order is now:

1. `-Dname=value` system property
2. environment variable
3. `.env` file

This matches how CI injects secrets. If you relied on `.env` overriding CI variables, remove that variable from CI.
Also note that `.env` is now in `.gitignore`. Keep a `.env.example` with placeholder values instead.

## 4. Network validation works in every browser

Nothing to change: `modulars.networkActions` keeps the same methods. It now also works in Edge, Firefox, Safari and
on Grid. Two behaviours did change:

- Response bodies are no longer printed in failure messages. Set `-Dsolidground.network.logBodies=true` locally if
  you need them.
- In Firefox and Safari, body checks work for `fetch` and `XMLHttpRequest` calls. Bodies of full page loads still
  need Chrome or Edge.

Force a capture method with `-Dsolidground.network.capture=cdp|bidi|in-page` if you need to.

## 5. Saved logins only restore on their own origin

`SharedAuthState.apply` and `ensureAuthenticated` now only restore `localStorage` and `sessionStorage` when the
landing page is on the same origin as the page where the login was captured. Pass a `landingUrl` on that origin.
Otherwise a warning is logged and only cookies are restored.

## 6. Document downloads are stricter

- Session cookies are only sent when the download URL has the same scheme, host and port as the open page. Secure
  cookies are never sent over http.
- Downloads over 200 MB are refused. Pass a different limit to the
  `DocumentDownloader(driver, dir, timeout, maxBytes)` constructor.

## 7. Video recording

`VideoRecorder` now accepts any Chromium driver, including Edge and Grid nodes. For Firefox and Safari, use Grid
recording instead: `DriverConfig.builder().recordVideoOnGrid(true)`.

## 8. Logging of typed values

Text typed into password and one-time-code inputs is now masked automatically, even through the short `typeText`
overloads.

## New in 2.0, optional to adopt

- `SolidDriver`, `DriverConfig`, `BrowserMatrix`, `SolidDriverListener` and `@SolidBrowser` for parallel and Grid
  runs
- `Api` for REST testing
- `Database` for JDBC queries, procedures and transactions
- `Expect` and `Matchers` for fluent and soft assertions
- `VisualCheck` and `AccessibilityCheck`, also available as `modulars.visual()` and `modulars.accessibility()`
