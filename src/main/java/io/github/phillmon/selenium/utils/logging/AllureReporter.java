package io.github.phillmon.selenium.utils.logging;

import io.qameta.allure.Allure;

/**
 * Sends log messages to the Allure test report as attachments, so
 * information messages, warnings, and errors logged during a test show
 * up alongside the test's result in the Allure report. This is the
 * default reporter LoggerUtil uses out of the box.
 */
public class AllureReporter implements TestReporter {
    /**
     * Creates a reporter that attaches log messages to the Allure report.
     */
    public AllureReporter() {
    }

    /**
     * Attaches the message to the Allure report under an INFO label.
     */
    @Override
    public void info(String message) {
        Allure.addAttachment("INFO", message);
    }

    /**
     * Attaches the message to the Allure report under a WARNING label.
     */
    @Override
    public void warning(String message) {
        Allure.addAttachment("WARNING", message);
    }

    /**
     * Attaches the message to the Allure report under an ERROR label.
     */
    @Override
    public void error(String message) {
        Allure.addAttachment("ERROR", message);
    }

    /**
     * Attaches the message and the exception's own message to the Allure
     * report under an ERROR label.
     */
    @Override
    public void error(String message, Throwable throwable) {
        Allure.addAttachment("ERROR", message + "\n\n" + throwable.getMessage());
    }

    /**
     * Attaches a PNG image to the current Allure step. Kept here so that
     * classes which may run without Allure never refer to it directly.
     *
     * @param name  the attachment name
     * @param image the PNG bytes
     */
    public static void attachPng(String name, byte[] image) {
        Allure.addAttachment(name, "image/png", new java.io.ByteArrayInputStream(image), "png");
    }
}
