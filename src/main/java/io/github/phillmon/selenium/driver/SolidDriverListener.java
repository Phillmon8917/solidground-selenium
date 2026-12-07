package io.github.phillmon.selenium.driver;

import org.testng.IInvokedMethod;
import org.testng.IInvokedMethodListener;
import org.testng.ITestResult;

/**
 * TestNG listener that starts a fresh browser before every test method
 * and quits it afterwards, on the test's own thread, so parallel tests
 * never share a browser. Register it with {@code @Listeners} or in
 * testng.xml.
 *
 * <p>The browser is chosen in this order: a {@link Browser} argument
 * from {@link BrowserMatrix}, a {@code browser} parameter in testng.xml,
 * then the environment (see {@link DriverConfig}). Each Grid session is
 * named after the test, so it is easy to find in the Grid UI.</p>
 */
public class SolidDriverListener implements IInvokedMethodListener {

    @Override
    public void beforeInvocation(IInvokedMethod method, ITestResult result) {
        if (!method.isTestMethod()) {
            return;
        }
        DriverConfig.Builder builder = DriverConfig.builder().fromEnvironment();
        String xmlBrowser = result.getTestContext().getCurrentXmlTest().getParameter("browser");
        if (xmlBrowser != null && !xmlBrowser.isBlank()) {
            builder.browser(xmlBrowser);
        }
        for (Object parameter : result.getParameters()) {
            if (parameter instanceof Browser browser) {
                builder.browser(browser);
                break;
            }
        }
        builder.sessionName(result.getTestClass().getRealClass().getSimpleName() + "." + result.getMethod().getMethodName());
        SolidDriver.start(builder.build());
    }

    @Override
    public void afterInvocation(IInvokedMethod method, ITestResult result) {
        if (method.isTestMethod()) {
            SolidDriver.quit();
        }
    }
}
