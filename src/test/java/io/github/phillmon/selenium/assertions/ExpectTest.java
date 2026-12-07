package io.github.phillmon.selenium.assertions;

import org.testng.annotations.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static io.github.phillmon.selenium.assertions.Matchers.*;
import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertFalse;
import static org.testng.Assert.assertThrows;
import static org.testng.Assert.assertTrue;

public class ExpectTest {

    @Test
    public void numbersCompareByValueAcrossTypes() {
        assertTrue(equalTo(5).matches(5L));
        assertTrue(equalTo(5).matches(new BigDecimal("5.00")));
        assertTrue(greaterThan(1).matches(1.5));
        assertFalse(equalTo(5).matches("5"));
    }

    @Test
    public void collectionAndStringMatchers() {
        assertTrue(hasSize(2).matches(List.of(1, 2)));
        assertTrue(hasSize(3).matches("abc"));
        assertTrue(hasItem(2).matches(List.of(1L, 2L)));
        assertTrue(hasItems("a", "b").matches(List.of("b", "a", "c")));
        assertTrue(hasKey("id").matches(Map.of("id", 1)));
        assertTrue(matchesPattern("[A-Z]{3}-\\d+").matches("ORD-12"));
        assertTrue(allOf(notNullValue(), startsWith("ab")).matches("abc"));
        assertTrue(anyOf(equalTo(1), equalTo(2)).matches(2));
    }

    @Test
    public void matcherNeverThrowsOnWrongTypes() {
        assertFalse(greaterThan(1).matches("not a number"));
    }

    @Test
    public void hardAssertionFailsWithDescription() {
        AssertionError error = expect(() -> Expect.that("order total", 5).isGreaterThan(10));
        assertTrue(error.getMessage().contains("order total"), error.getMessage());
        assertTrue(error.getMessage().contains("greater than 10"), error.getMessage());
    }

    @Test
    public void softAssertionsReportEveryFailureTogether() {
        Expect.Soft soft = Expect.soft();
        soft.that("a", 1).isEqualTo(2);
        soft.that("b", "x").contains("y");
        soft.that("c", 3).isEqualTo(3);
        assertEquals(soft.failures().size(), 2);
        AssertionError error = expect(soft::assertAll);
        assertTrue(error.getMessage().startsWith("2 assertion(s) failed"), error.getMessage());
    }

    @Test
    public void passingChainsReturnNormally() {
        Expect.that(List.of(1, 2, 3)).hasSize(3).matches(hasItem(2)).isNotNull();
        assertThrows(AssertionError.class, () -> Expect.that(null).isNotNull());
    }

    private static AssertionError expect(Runnable runnable) {
        try {
            runnable.run();
        } catch (AssertionError e) {
            return e;
        }
        throw new IllegalStateException("expected an AssertionError");
    }
}
