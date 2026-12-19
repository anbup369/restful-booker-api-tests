package com.herokuapp.restfulbooker.filters;

import com.herokuapp.restfulbooker.auth.TokenManager;
import io.restassured.filter.Filter;
import io.restassured.filter.FilterContext;
import io.restassured.response.Response;
import io.restassured.specification.FilterableRequestSpecification;
import io.restassured.specification.FilterableResponseSpecification;

/**
 * Injects Restful-Booker Cookie authentication (Cookie: token=<token>) when auth is enabled
 * and no Cookie or Authorization header is already provided.
 */
public class AuthFilter implements Filter {

    @Override
    public Response filter(FilterableRequestSpecification requestSpec,
                           FilterableResponseSpecification responseSpec,
                           FilterContext ctx) {
        boolean hasCookie = requestSpec.getHeaders().hasHeaderWithName("Cookie");
        boolean hasAuth = requestSpec.getHeaders().hasHeaderWithName("Authorization");

        if (TokenManager.isAuthEnabled() && !hasCookie && !hasAuth) {
            String token = TokenManager.getToken();
            if (token != null && !token.isBlank()) {
                requestSpec.header("Cookie", "token=" + token);
            }
        }
        return ctx.next(requestSpec, responseSpec);
    }
}
