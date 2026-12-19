package com.herokuapp.restfulbooker.client;

import com.herokuapp.restfulbooker.specs.SpecFactory;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;

import java.util.Map;

import static io.restassured.RestAssured.given;

/**
 * Reusable HTTP client wrapper over REST Assured.
 */
public class RestClient {

    public Response get(String path) {
        return get(SpecFactory.defaultRequestSpec(), path);
    }

    public Response get(String path, Map<String, ?> queryParams) {
        return get(SpecFactory.defaultRequestSpec(), path, queryParams);
    }

    public Response get(String path, Map<String, String> headers, Map<String, ?> queryParams) {
        return get(SpecFactory.requestSpec(headers), path, queryParams);
    }

    public Response get(RequestSpecification spec, String path) {
        return given()
                .spec(spec)
                .when()
                .get(path)
                .then()
                .extract()
                .response();
    }

    public Response get(RequestSpecification spec, String path, Map<String, ?> queryParams) {
        RequestSpecification request = given().spec(spec);
        if (queryParams != null && !queryParams.isEmpty()) {
            request.queryParams(queryParams);
        }
        return request
                .when()
                .get(path)
                .then()
                .extract()
                .response();
    }

    public Response post(String path, Object body) {
        return post(SpecFactory.defaultRequestSpec(), path, body);
    }

    public Response post(String path, Map<String, String> headers, Object body) {
        return post(SpecFactory.requestSpec(headers), path, body);
    }

    public Response post(RequestSpecification spec, String path, Object body) {
        RequestSpecification request = given().spec(spec);
        if (body != null) {
            request.body(body);
        }
        return request
                .when()
                .post(path)
                .then()
                .extract()
                .response();
    }

    public Response put(String path, Object body) {
        return put(SpecFactory.defaultRequestSpec(), path, body);
    }

    public Response put(String path, Map<String, String> headers, Object body) {
        return put(SpecFactory.requestSpec(headers), path, body);
    }

    public Response put(RequestSpecification spec, String path, Object body) {
        RequestSpecification request = given().spec(spec);
        if (body != null) {
            request.body(body);
        }
        return request
                .when()
                .put(path)
                .then()
                .extract()
                .response();
    }

    public Response patch(String path, Object body) {
        return patch(SpecFactory.defaultRequestSpec(), path, body);
    }

    public Response patch(String path, Map<String, String> headers, Object body) {
        return patch(SpecFactory.requestSpec(headers), path, body);
    }

    public Response patch(RequestSpecification spec, String path, Object body) {
        RequestSpecification request = given().spec(spec);
        if (body != null) {
            request.body(body);
        }
        return request
                .when()
                .patch(path)
                .then()
                .extract()
                .response();
    }

    public Response delete(String path) {
        return delete(SpecFactory.defaultRequestSpec(), path);
    }

    public Response delete(String path, Map<String, String> headers) {
        return delete(SpecFactory.requestSpec(headers), path);
    }

    public Response delete(RequestSpecification spec, String path) {
        return given()
                .spec(spec)
                .when()
                .delete(path)
                .then()
                .extract()
                .response();
    }
}
