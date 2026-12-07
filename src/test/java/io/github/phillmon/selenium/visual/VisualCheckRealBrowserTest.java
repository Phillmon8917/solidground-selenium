package io.github.phillmon.selenium.visual;

import io.github.phillmon.selenium.driver.DriverConfig;
import io.github.phillmon.selenium.driver.DriverFactory;
import org.openqa.selenium.By;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebDriver;
import org.testng.annotations.AfterClass;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.testng.Assert.assertThrows;
import static org.testng.Assert.assertTrue;

@Test(groups = "browser")
public class VisualCheckRealBrowserTest {
    private static final String PAGE = "data:text/html,<html><body style='margin:0'>"
            + "<div id='box' style='width:200px;height:100px;background:%23336699'></div>"
            + "<div id='clock'>12:00:01</div></body></html>";
    private WebDriver driver;
    private Path baselines;
    private Path output;

    @BeforeClass
    public void start() throws IOException {
        driver = DriverFactory.create(DriverConfig.fromEnvironment());
        baselines = Files.createTempDirectory("baselines");
        output = Files.createTempDirectory("visual-out");
    }

    @AfterMethod(alwaysRun = true)
    public void clearProperties() {
        System.clearProperty("solidground.visual.strict");
    }

    @AfterClass(alwaysRun = true)
    public void stop() {
        if (driver != null) driver.quit();
    }

    private VisualCheck check() {
        return VisualCheck.on(driver).baselineDirectory(baselines).outputDirectory(output);
    }

    @Test
    public void createsThenMatchesABaselineAndCatchesChanges() throws IOException {
        System.setProperty("solidground.visual.strict", "false");
        driver.get(PAGE);
        check().matchesBaseline("box", By.id("box"));
        check().matchesBaseline("box", By.id("box"));

        ((JavascriptExecutor) driver).executeScript("document.getElementById('box').style.background = '#993333';");
        assertThrows(AssertionError.class, () -> check().matchesBaseline("box", By.id("box")));
        try (var files = Files.list(output)) {
            assertTrue(files.anyMatch(f -> f.getFileName().toString().endsWith("--diff.png")), "diff image written");
        }
    }

    @Test
    public void masksHideChangingContent() {
        System.setProperty("solidground.visual.strict", "false");
        driver.get(PAGE);
        check().mask(By.id("clock")).matchesBaseline("page-masked");
        ((JavascriptExecutor) driver).executeScript("document.getElementById('clock').textContent = '12:59:59';");
        check().mask(By.id("clock")).matchesBaseline("page-masked");
    }

    @Test
    public void strictModeRefusesToCreateBaselines() {
        System.setProperty("solidground.visual.strict", "true");
        driver.get(PAGE);
        assertThrows(AssertionError.class, () -> check().matchesBaseline("never-reviewed"));
    }

    @Test
    public void rejectsUnsafeBaselineNames() {
        assertThrows(IllegalArgumentException.class, () -> check().matchesBaseline("../../etc/passwd"));
    }
}
