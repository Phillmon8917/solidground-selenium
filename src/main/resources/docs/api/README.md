# api: REST testing

```java
ApiRequest base = Api.given().baseUri("https://api.example.com").basePath("/v2").bearer(EnvLoader.get("API_TOKEN"));

Api.given(base).pathParam("id", 7).when().get("/orders/{id}")
   .then().statusCode(200)
   .body("items.size()", Matchers.greaterThan(0))
   .body("customer.email", Matchers.endsWith("@example.com"));

String id = Api.given(base).json(Map.of("sku", "A-1")).post("/orders").then().statusCode(201).extract().path("id", String.class);
```

| Class | Purpose |
| --- | --- |
| `Api` | `given()` and `given(base)` (copies a shared base). |
| `ApiRequest` | Headers, query, path and form params, JSON and raw bodies, bearer and basic auth, cookies, `cookiesFrom(driver)`, timeouts, redirects, size limit. |
| `ApiResponse` | Status, headers, body as text, bytes or JSON, `path(...)`, `as(Type.class)`, time. |
| `ApiAssert` | `statusCode`, `isSuccessful`, `header`, `contentType`, `body(path, matcher)`, `timeBelow`, `extract`. |
| `JsonPath` | `a.b[0].c`, `items[-1]`, `items.id`, `items.size()`. |

Redirects are off by default. When on, credentials are dropped if the origin changes, and https is never
downgraded to http.
