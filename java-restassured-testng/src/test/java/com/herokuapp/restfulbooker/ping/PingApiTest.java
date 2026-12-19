package com.herokuapp.restfulbooker.ping;

import com.herokuapp.restfulbooker.base.BaseTest;
import com.herokuapp.restfulbooker.specs.SpecFactory;
import com.herokuapp.restfulbooker.utils.RetryUtils;
import io.restassured.response.Response;
import org.testng.annotations.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests for GET /ping health check and unsupported methods (RB-PING-001, RB-PING-002).
 */
public class PingApiTest extends BaseTest {

    @Test(groups = {"smoke", "regression"}, description = "RB-PING-001: GET /ping returns 201 Created")
    public void testHealthCheckPing() {
        Response response = RetryUtils.executeWithRetry(() -> pingService.ping(), 3, 500);
        response.then().spec(SpecFactory.textResponseSpec(201));
        assertThat(response.asString().trim()).isEqualTo("Created");
    }

    @Test(groups = {"negative", "security", "regression"},
            description = "RB-PING-002: Unsupported HTTP method POST /ping returns 405 Method Not Allowed")
    public void testUnsupportedMethodOnPingReturns405() {
        Response response = pingService.postPing();
        assertThat(response.statusCode())
                .as("RB-PING-002: Standard HTTP expects 405 Method Not Allowed on POST /ping")
                .isEqualTo(405);
    }
}
