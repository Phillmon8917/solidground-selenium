package io.github.phillmon.selenium.driver;

import org.testng.annotations.DataProvider;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * A TestNG data provider that runs a test once per browser, in parallel.
 * The browsers come from {@code solidground.browsers} /
 * {@code SOLIDGROUND_BROWSERS} (comma separated, default
 * "chrome,firefox,edge").
 *
 * <pre>{@code
 * @Test(dataProvider = "browsers", dataProviderClass = BrowserMatrix.class)
 * public void checkout(Browser browser) {
 *     WebDriver driver = SolidDriver.get(); // started for this browser by SolidDriverListener
 * }
 * }</pre>
 *
 * <p>Set {@code data-provider-thread-count} in testng.xml (or
 * {@code -Ddataproviderthreadcount}) to how many browsers may run at
 * once, usually the Grid's free slots.</p>
 */
public final class BrowserMatrix {
    private BrowserMatrix() {
    }

    /** @return one row per configured browser */
    @DataProvider(name = "browsers", parallel = true)
    public static Object[][] browsers() {
        return configured().stream().map(b -> new Object[]{b}).toArray(Object[][]::new);
    }

    /** @return the configured browsers, without duplicates, in the order given */
    public static Set<Browser> configured() {
        String value = DriverConfig.setting("solidground.browsers").orElse("chrome,firefox,edge");
        Set<Browser> browsers = new LinkedHashSet<>();
        Arrays.stream(value.split(",")).map(String::trim).filter(s -> !s.isEmpty()).map(Browser::from)
                .forEach(browsers::add);
        if (browsers.isEmpty()) {
            throw new IllegalArgumentException("solidground.browsers lists no browsers");
        }
        return browsers;
    }
}
