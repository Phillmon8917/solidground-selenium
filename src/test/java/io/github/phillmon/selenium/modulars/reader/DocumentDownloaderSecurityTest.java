package io.github.phillmon.selenium.modulars.reader;

import org.testng.annotations.Test;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertFalse;
import static org.testng.Assert.assertTrue;

public class DocumentDownloaderSecurityTest {

    @Test
    public void cookiePathsFollowRfc6265() {
        assertTrue(DocumentDownloader.pathMatches("/files/a.pdf", "/"));
        assertTrue(DocumentDownloader.pathMatches("/files/a.pdf", "/files"));
        assertTrue(DocumentDownloader.pathMatches("/files/a.pdf", "/files/"));
        assertTrue(DocumentDownloader.pathMatches("/files", "/files"));
        assertFalse(DocumentDownloader.pathMatches("/filesystem/a.pdf", "/files"));
        assertFalse(DocumentDownloader.pathMatches("/other/a.pdf", "/files"));
    }

    @Test
    public void redactsQueryStringsAndFragments() {
        assertEquals(DocumentDownloader.redact("https://a/doc.pdf?sig=abc"), "https://a/doc.pdf?[redacted]");
        assertEquals(DocumentDownloader.redact("https://a/doc.pdf#t=1"), "https://a/doc.pdf?[redacted]");
        assertEquals(DocumentDownloader.redact("https://a/doc.pdf"), "https://a/doc.pdf");
    }
}
