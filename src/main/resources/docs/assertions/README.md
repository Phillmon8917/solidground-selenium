# assertions: Expect and Matchers

```java
Expect.that("cart total", total).isGreaterThan(0).matches(Matchers.lessThan(10_000));

Expect.Soft soft = Expect.soft();
soft.that("title", page.title()).contains("Checkout");
soft.that("items", page.items()).hasSize(3);
soft.assertAll();                      // one failure listing every broken check
```

`Matchers` includes equalTo, not, nullValue, notNullValue, containsString, startsWith, endsWith, matchesPattern,
hasSize, empty, hasItem, hasItems, everyItem, hasKey, oneOf, greaterThan, lessThan, between, closeTo, allOf, anyOf
and `of(predicate, description)`. Numbers compare by value across Integer, Long, Double and BigDecimal.
