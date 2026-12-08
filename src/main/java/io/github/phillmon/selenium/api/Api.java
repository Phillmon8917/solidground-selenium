package io.github.phillmon.selenium.api;

/**
 * Entry point for API testing in the given/when/then style, built on the
 * JDK's HTTP client with no extra dependencies.
 *
 * <pre>{@code
 * Api.given()
 *    .baseUri("https://api.example.com")
 *    .bearer(EnvLoader.get("API_TOKEN"))
 *    .json(Map.of("sku", "A-1", "qty", 2))
 * .when()
 *    .post("/orders")
 * .then()
 *    .statusCode(201)
 *    .body("id", Matchers.notNullValue())
 *    .body("items.size()", Matchers.equalTo(1));
 *
 * // Reuse the browser's login for the same site:
 * Api.given().baseUri(appUrl).cookiesFrom(driver).get("/api/me").then().isSuccessful();
 * }</pre>
 */
public final class Api {
    private Api() {
    }

    /** @return a new, empty request */
    public static ApiRequest given() {
        return new ApiRequest();
    }

    /** @return a new request copied from a shared base, which is left unchanged */
    public static ApiRequest given(ApiRequest base) {
        return base.copy();
    }
}
