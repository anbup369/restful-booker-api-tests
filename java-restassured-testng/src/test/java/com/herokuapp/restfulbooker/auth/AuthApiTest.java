package com.herokuapp.restfulbooker.auth;

import com.herokuapp.restfulbooker.base.BaseTest;
import com.herokuapp.restfulbooker.config.ConfigManager;
import com.herokuapp.restfulbooker.models.AuthResponse;
import com.herokuapp.restfulbooker.models.Booking;
import com.herokuapp.restfulbooker.specs.SpecFactory;
import com.herokuapp.restfulbooker.utils.TestDataFactory;
import io.restassured.module.jsv.JsonSchemaValidator;
import io.restassured.response.Response;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests for POST /auth token creation, validation, and reuse (RB-AUTH-001 to RB-AUTH-003).
 */
public class AuthApiTest extends BaseTest {

    @DataProvider(name = "invalidAuthScenarios")
    public Object[][] invalidAuthScenarios() {
        return new Object[][]{
                {"wrong-password", "application/json", Map.of("username", "admin", "password", "wrong-password"), 401},
                {"wrong-username", "application/json", Map.of("username", "invalid-user", "password", "password123"), 401},
                {"missing-password", "application/json", Map.of("username", "admin"), 400},
                {"missing-username", "application/json", Map.of("password", "password123"), 400},
                {"empty-json", "application/json", Map.of(), 400},
                {"empty-strings", "application/json", Map.of("username", "", "password", ""), 400},
                {"malformed-json", "application/json", "{ \"username\": \"admin\", ", 400},
                {"unsupported-content-type", "text/plain", "username=admin&password=password123", 415}
        };
    }

    @Test(groups = {"smoke", "regression"},
            description = "RB-AUTH-001 & RB-CONTRACT-001: Valid credentials return 200 and match auth-schema.json")
    public void testCreateTokenWithValidCredentials() {
        String username = ConfigManager.get("auth.username", "admin");
        String password = ConfigManager.get("auth.password", "password123");

        Response response = authService.createToken(username, password);
        response.then()
                .spec(SpecFactory.jsonResponseSpec(200))
                .body(JsonSchemaValidator.matchesJsonSchemaInClasspath("schemas/auth-schema.json"));

        AuthResponse auth = response.as(AuthResponse.class);
        assertThat(auth.getToken()).isNotBlank();
    }

    @Test(dataProvider = "invalidAuthScenarios", groups = {"negative", "regression"},
            description = "RB-AUTH-002: Negative auth scenarios return standard 401/400/415 without issuing a token")
    public void testCreateTokenNegativeVariations(String scenario, String contentType, Object payload, int expectedStatus) {
        Response response = authService.createTokenRaw(null, contentType, "application/json", payload);
        assertThat(response.statusCode())
                .as("RB-AUTH-002 [%s]: Expected %d but got %d", scenario, expectedStatus, response.statusCode())
                .isEqualTo(expectedStatus);

        if (response.contentType() != null && response.contentType().contains("application/json")) {
            assertThat(response.jsonPath().getString("token")).isNull();
        }
    }

    @Test(groups = {"regression"},
            description = "RB-AUTH-003: Token reuse across PUT/PATCH/DELETE and multi-token generation")
    public void testTokenReuseAndMultipleTokens() {
        String username = ConfigManager.get("auth.username", "admin");
        String password = ConfigManager.get("auth.password", "password123");

        String token1 = authService.createToken(username, password).jsonPath().getString("token");
        String token2 = authService.createToken(username, password).jsonPath().getString("token");
        assertThat(token1).isNotBlank();
        assertThat(token2).isNotBlank().isNotEqualTo(token1);

        int bookingId = createAndTrackBooking(TestDataFactory.uniqueBooking());
        Map<String, String> cookieAuth = Map.of("Cookie", "token=" + token1);

        Booking updated = TestDataFactory.uniqueBooking();
        Response putResp = bookingService.updateBookingWithHeaders(bookingId, cookieAuth, updated);
        assertThat(putResp.statusCode()).isEqualTo(200);

        Response patchResp = bookingService.partialUpdateBookingWithHeaders(
                bookingId, cookieAuth, Map.of("firstname", "PatchedWithToken1"));
        assertThat(patchResp.statusCode()).isEqualTo(200);
        assertThat(patchResp.jsonPath().getString("firstname")).isEqualTo("PatchedWithToken1");

        Response deleteResp = bookingService.deleteBookingWithHeaders(bookingId, cookieAuth);
        assertThat(deleteResp.statusCode()).isEqualTo(201);
    }
}
