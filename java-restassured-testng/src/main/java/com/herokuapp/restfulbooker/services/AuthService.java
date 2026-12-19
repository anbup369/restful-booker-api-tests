package com.herokuapp.restfulbooker.services;

import com.herokuapp.restfulbooker.client.RestClient;
import com.herokuapp.restfulbooker.models.AuthRequest;
import com.herokuapp.restfulbooker.specs.SpecFactory;
import io.restassured.response.Response;

import java.util.Map;

/**
 * Service client for /auth token creation endpoint.
 */
public class AuthService {

    private static final String AUTH_PATH = "/auth";
    private final RestClient client;

    public AuthService() {
        this.client = new RestClient();
    }

    public Response createToken(String username, String password) {
        return createToken(new AuthRequest(username, password));
    }

    public Response createToken(Object payload) {
        return client.post(SpecFactory.unauthenticatedRequestSpec(), AUTH_PATH, payload);
    }

    public Response createToken(Map<String, String> headers, Object payload) {
        return client.post(SpecFactory.unauthenticatedRequestSpec(headers), AUTH_PATH, payload);
    }

    public Response createTokenRaw(Map<String, String> headers, String contentType, String accept, Object body) {
        return client.post(SpecFactory.rawRequestSpec(headers, contentType, accept, false), AUTH_PATH, body);
    }
}
