package com.herokuapp.restfulbooker.filters;

import io.restassured.filter.Filter;
import io.restassured.filter.FilterContext;
import io.restassured.response.Response;
import io.restassured.specification.FilterableRequestSpecification;
import io.restassured.specification.FilterableResponseSpecification;

import java.util.UUID;

/**
 * Attaches a unique X-Correlation-ID header to each outgoing request for distributed tracing.
 */
public class CorrelationIdFilter implements Filter {

    public static final String HEADER_NAME = "X-Correlation-ID";

    @Override
    public Response filter(FilterableRequestSpecification requestSpec,
                           FilterableResponseSpecification responseSpec,
                           FilterContext ctx) {
        if (!requestSpec.getHeaders().hasHeaderWithName(HEADER_NAME)) {
            requestSpec.header(HEADER_NAME, UUID.randomUUID().toString());
        }
        return ctx.next(requestSpec, responseSpec);
    }
}
