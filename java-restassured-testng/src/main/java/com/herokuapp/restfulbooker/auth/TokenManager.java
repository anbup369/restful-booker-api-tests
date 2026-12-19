package com.herokuapp.restfulbooker.auth;

import com.herokuapp.restfulbooker.config.ConfigManager;
import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import io.restassured.response.Response;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;

/**
 * Thread-safe token cache and credential helper for Restful-Booker POST /auth.
 */
public final class TokenManager {

    private static volatile String cachedToken;

    private TokenManager() {
    }

    public static boolean isAuthEnabled() {
        return ConfigManager.getBoolean("auth.enabled", true);
    }

    public static String getToken() {
        if (!isAuthEnabled()) {
            return null;
        }
        if (cachedToken == null) {
            synchronized (TokenManager.class) {
                if (cachedToken == null) {
                    cachedToken = fetchNewToken();
                }
            }
        }
        return cachedToken;
    }

    public static void invalidate() {
        synchronized (TokenManager.class) {
            cachedToken = null;
        }
    }

    /**
     * Requests a fresh token directly from POST /auth without invoking AuthFilter.
     */
    public static String fetchNewToken() {
        String baseUrl = ConfigManager.get("base.url");
        String endpoint = ConfigManager.get("auth.token.endpoint", "/auth");
        String username = ConfigManager.get("auth.username", "admin");
        String password = ConfigManager.get("auth.password", "password123");

        Response response = RestAssured.given()
                .baseUri(baseUrl)
                .contentType(ContentType.JSON)
                .accept(ContentType.JSON)
                .body(Map.of("username", username, "password", password))
                .when()
                .post(endpoint)
                .andReturn();

        if (response.statusCode() != 200) {
            throw new IllegalStateException("Failed to obtain auth token from " + endpoint
                    + ", status=" + response.statusCode());
        }
        String token = response.jsonPath().getString("token");
        if (token == null || token.isBlank()) {
            throw new IllegalStateException("Auth response did not contain a valid token: " + response.asString());
        }
        return token;
    }

    /**
     * Builds the HTTP Basic Authorization header value from configured credentials.
     */
    public static String getBasicAuthHeader() {
        String username = ConfigManager.get("auth.username", "admin");
        String password = ConfigManager.get("auth.password", "password123");
        String encoded = Base64.getEncoder()
                .encodeToString((username + ":" + password).getBytes(StandardCharsets.UTF_8));
        return "Basic " + encoded;
    }
}
