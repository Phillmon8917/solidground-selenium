package io.github.phillmon.selenium.driver;

import org.testng.IInvokedMethod;
import org.testng.IInvokedMethodListener;
import org.testng.ITestResult;

/**
 * TestNG listener that starts a fresh browser before every test method
 * and quits it afterwards, on the test's own thread, so parallel tests
 * never share a browser. Register it with {@code @Listeners} on the test
 * class, or in testng.xml together with {@link SolidBrowser} on the
 * classes or methods that need a browser.
 *
 * <p>The browser is chosen in this order: a {@link Browser} argument
 * from {@link BrowserMatrix}, a {@code browser} parameter in testng.xml,
 * then the environment (see {@link DriverConfig}). Each Grid session is
 * named after the test, so it is easy to find in the Grid UI.</p>
 */
public class SolidDriverListener implements IInvokedMethodListener {

    @Override
    public void beforeInvocation(IInvokedMethod method, ITestResult result) {
        if (!method.isTestMethod() || !wantsBrowser(result)) {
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
        if (method.isTestMethod() && wantsBrowser(result)) {
            SolidDriver.quit();
        }
    }

    /**
     * A test gets a browser when its method or class carries
     * {@link SolidBrowser}, or its class declares this listener in
     * {@code @Listeners}. TestNG registers listeners suite-wide, so
     * without this check every unit test in the run would start one.
     */
    static boolean wantsBrowser(ITestResult result) {
        Class<?> testClass = result.getTestClass().getRealClass();
        java.lang.reflect.Method method = result.getMethod().getConstructorOrMethod().getMethod();
        if ((method != null && method.isAnnotationPresent(SolidBrowser.class))
                || testClass.isAnnotationPresent(SolidBrowser.class)) {
            return true;
        }
        for (Class<?> c = testClass; c != null && c != Object.class; c = c.getSuperclass()) {
            org.testng.annotations.Listeners listeners = c.getDeclaredAnnotation(org.testng.annotations.Listeners.class);
            if (listeners != null) {
                for (Class<?> listener : listeners.value()) {
                    if (SolidDriverListener.class.isAssignableFrom(listener)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }
}
