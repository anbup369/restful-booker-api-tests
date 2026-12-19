package com.herokuapp.restfulbooker.services;

import com.herokuapp.restfulbooker.client.RestClient;
import com.herokuapp.restfulbooker.specs.SpecFactory;
import io.restassured.response.Response;

import java.util.Map;

/**
 * Service client for /ping health check endpoint.
 */
public class PingService {

    private static final String PING_PATH = "/ping";
    private final RestClient client;

    public PingService() {
        this.client = new RestClient();
    }

    public Response ping() {
        return client.get(SpecFactory.unauthenticatedRequestSpec(), PING_PATH);
    }

    public Response pingWithHeaders(Map<String, String> headers) {
        return client.get(SpecFactory.unauthenticatedRequestSpec(headers), PING_PATH);
    }

    public Response postPing() {
        return client.post(SpecFactory.unauthenticatedRequestSpec(), PING_PATH, "");
    }
}
