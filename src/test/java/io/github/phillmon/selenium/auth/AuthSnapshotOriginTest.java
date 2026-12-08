package io.github.phillmon.selenium.auth;

import org.testng.annotations.Test;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertNotEquals;
import static org.testng.Assert.assertNull;

public class AuthSnapshotOriginTest {

    @Test
    public void defaultPortsAreFilledIn() {
        assertEquals(AuthSnapshot.origin("https://App.example.com/login"), "https://app.example.com:443");
        assertEquals(AuthSnapshot.origin("https://app.example.com:443/x"), "https://app.example.com:443");
        assertEquals(AuthSnapshot.origin("http://localhost:8080/"), "http://localhost:8080");
    }

    @Test
    public void schemeHostAndPortAllCount() {
        assertNotEquals(AuthSnapshot.origin("https://app.example.com"), AuthSnapshot.origin("http://app.example.com"));
        assertNotEquals(AuthSnapshot.origin("https://app.example.com"), AuthSnapshot.origin("https://evil.example.com"));
        assertNotEquals(AuthSnapshot.origin("https://app.example.com"), AuthSnapshot.origin("https://app.example.com:8443"));
    }

    @Test
    public void pagesWithoutAHostHaveNoOrigin() {
        assertNull(AuthSnapshot.origin("about:blank"));
        assertNull(AuthSnapshot.origin("data:,hello"));
        assertNull(AuthSnapshot.origin(null));
    }
}
