package io.github.phillmon.selenium.api;

import org.testng.annotations.Test;

import java.util.List;
import java.util.Map;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertNull;
import static org.testng.Assert.assertSame;

public class JsonPathTest {
    private final Map<String, Object> doc = Map.of(
            "user", Map.of("name", "Ayanda"),
            "items", List.of(Map.of("id", 1, "tags", List.of("a", "b")), Map.of("id", 2, "tags", List.of())));

    @Test
    public void readsNestedFieldsIndexesAndSizes() {
        assertEquals(JsonPath.read(doc, "user.name"), "Ayanda");
        assertEquals(JsonPath.read(doc, "$.user.name"), "Ayanda");
        assertEquals(JsonPath.read(doc, "items[0].id"), 1);
        assertEquals(JsonPath.read(doc, "items[-1].id"), 2);
        assertEquals(JsonPath.read(doc, "items[0].tags[1]"), "b");
        assertEquals(JsonPath.read(doc, "items.size()"), 2);
        assertEquals(JsonPath.read(doc, "items.id"), List.of(1, 2));
    }

    @Test
    public void returnsNullForMissingSteps() {
        assertNull(JsonPath.read(doc, "user.age"));
        assertNull(JsonPath.read(doc, "items[5].id"));
        assertNull(JsonPath.read(doc, "nothing.here[0]"));
    }

    @Test
    public void rootPathReturnsTheDocument() {
        assertSame(JsonPath.read(doc, "$"), doc);
        assertSame(JsonPath.read(doc, ""), doc);
    }
}
