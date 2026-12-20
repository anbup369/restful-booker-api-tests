package com.herokuapp.restfulbooker.specs;

import com.herokuapp.restfulbooker.config.ConfigManager;
import com.herokuapp.restfulbooker.filters.AuthFilter;
import com.herokuapp.restfulbooker.filters.CorrelationIdFilter;
import io.qameta.allure.restassured.AllureRestAssured;
import io.restassured.RestAssured;
import io.restassured.builder.RequestSpecBuilder;
import io.restassured.builder.ResponseSpecBuilder;
import io.restassured.config.HttpClientConfig;
import io.restassured.config.LogConfig;
import io.restassured.config.RestAssuredConfig;
import io.restassured.filter.log.LogDetail;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import io.restassured.specification.ResponseSpecification;

import java.util.Map;
import java.util.Set;

/**
 * Central factory for REST Assured RequestSpecification and ResponseSpecification instances.
 */
public final class SpecFactory {

    private static final AuthFilter AUTH_FILTER = new AuthFilter();
    private static final CorrelationIdFilter CORRELATION_ID_FILTER = new CorrelationIdFilter();
    private static final AllureRestAssured ALLURE_FILTER = new AllureRestAssured();
    private static final Set<String> REDACTED_HEADERS = Set.of("Authorization", "Cookie");

    private SpecFactory() {
    }

    private static RestAssuredConfig buildConfig() {
        int timeoutMs = ConfigManager.getInt("request.timeout.ms", 15000);
        return RestAssured.config()
                .logConfig(LogConfig.logConfig().blacklistHeaders(REDACTED_HEADERS))
                .httpClient(HttpClientConfig.httpClientConfig()
                        .setParam("http.connection.timeout", timeoutMs)
                        .setParam("http.socket.timeout", timeoutMs));
    }

    private static RequestSpecBuilder baseBuilder(boolean includeAuth) {
        RequestSpecBuilder builder = new RequestSpecBuilder()
                .setBaseUri(ConfigManager.get("base.url"))
                .setConfig(buildConfig())
                .addFilter(CORRELATION_ID_FILTER);

        if (includeAuth) {
            builder.addFilter(AUTH_FILTER);
        }
        builder.addFilter(ALLURE_FILTER);
        if (ConfigManager.getBoolean("log.all", false)) {
            builder.log(LogDetail.ALL);
        }
        return builder;
    }

    public static RequestSpecification defaultRequestSpec() {
        return requestSpec(null);
    }

    public static RequestSpecification requestSpec(Map<String, String> headers) {
        RequestSpecBuilder builder = baseBuilder(true)
                .setContentType(ContentType.JSON)
                .setAccept("application/json");
        if (headers != null && !headers.isEmpty()) {
            builder.addHeaders(headers);
        }
        return builder.build();
    }

    public static RequestSpecification unauthenticatedRequestSpec() {
        return unauthenticatedRequestSpec(null);
    }

    public static RequestSpecification unauthenticatedRequestSpec(Map<String, String> headers) {
        RequestSpecBuilder builder = baseBuilder(false)
                .setContentType(ContentType.JSON)
                .setAccept("application/json");
        if (headers != null && !headers.isEmpty()) {
            builder.addHeaders(headers);
        }
        return builder.build();
    }

    /**
     * Flexible spec for XML content negotiation, unsupported media types, or custom header tests.
     */
    public static RequestSpecification rawRequestSpec(Map<String, String> headers,
                                                      String contentType,
                                                      String accept,
                                                      boolean includeAuth) {
        RequestSpecBuilder builder = baseBuilder(includeAuth);
        if (contentType != null && !contentType.isBlank()) {
            builder.setContentType(contentType);
        }
        if (accept != null && !accept.isBlank()) {
            builder.setAccept(accept);
        }
        if (headers != null && !headers.isEmpty()) {
            builder.addHeaders(headers);
        }
        return builder.build();
    }

    public static ResponseSpecification jsonResponseSpec(int expectedStatusCode) {
        return new ResponseSpecBuilder()
                .expectStatusCode(expectedStatusCode)
                .expectContentType(ContentType.JSON)
                .build();
    }

    public static ResponseSpecification statusResponseSpec(int expectedStatusCode) {
        return new ResponseSpecBuilder()
                .expectStatusCode(expectedStatusCode)
                .build();
    }

    public static ResponseSpecification textResponseSpec(int expectedStatusCode) {
        return new ResponseSpecBuilder()
                .expectStatusCode(expectedStatusCode)
                .expectContentType(ContentType.TEXT)
                .build();
    }

    public static ResponseSpecification xmlResponseSpec(int expectedStatusCode) {
        return new ResponseSpecBuilder()
                .expectStatusCode(expectedStatusCode)
                .expectContentType(ContentType.XML)
                .build();
    }
}
