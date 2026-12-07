# driver: parallel, cross-browser and Grid runs

| Class | Purpose |
| --- | --- |
| `Browser` | CHROME, EDGE, FIREFOX, SAFARI; `Browser.from("msedge")` accepts common spellings. |
| `DriverConfig` | Immutable description of one session. `DriverConfig.fromEnvironment()` reads `solidground.*` settings. |
| `DriverFactory` | `create(config)` starts the browser; `options(config)` builds the options for further tweaking. |
| `SolidDriver` | One browser per thread: `start()`, `get()`, `quit()`, `builder()...start()`. |
| `BrowserMatrix` | TestNG data provider `browsers`, one parallel row per browser in `solidground.browsers`. |
| `SolidDriverListener` | Starts and quits a browser around each test method that wants one. |
| `@SolidBrowser` | Marks classes or methods that need a browser when the listener is registered in testng.xml. |

```java
@Listeners(SolidDriverListener.class)
public class SearchTest {
    @Test(dataProvider = "browsers", dataProviderClass = BrowserMatrix.class)
    public void finds(Browser browser) {
        WebDriver driver = SolidDriver.get();
        driver.get("https://example.com");
    }
}
```

testng.xml for classic cross-browser runs:

```xml
<suite name="cross" parallel="tests" thread-count="3">
  <listeners><listener class-name="io.github.phillmon.selenium.driver.SolidDriverListener"/></listeners>
  <test name="chrome"><parameter name="browser" value="chrome"/><classes><class name="my.SearchTest"/></classes></test>
  <test name="firefox"><parameter name="browser" value="firefox"/><classes><class name="my.SearchTest"/></classes></test>
  <test name="edge"><parameter name="browser" value="edge"/><classes><class name="my.SearchTest"/></classes></test>
</suite>
```

WebDriver BiDi is on by default (`webSocketUrl=true`) for Chrome, Edge and Firefox, which network validation uses.
