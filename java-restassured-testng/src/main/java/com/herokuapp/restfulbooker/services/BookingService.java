package com.herokuapp.restfulbooker.services;

import com.herokuapp.restfulbooker.client.RestClient;
import com.herokuapp.restfulbooker.specs.SpecFactory;
import io.restassured.response.Response;

import java.util.Map;

/**
 * Service client for /booking endpoints (CRUD, search, XML negotiation, and negative testing).
 */
public class BookingService {

    private static final String BOOKING_PATH = "/booking";
    private final RestClient client;

    public BookingService() {
        this.client = new RestClient();
    }

    public Response getBookingIds() {
        return client.get(SpecFactory.unauthenticatedRequestSpec(), BOOKING_PATH);
    }

    public Response getBookingIds(Map<String, ?> queryParams) {
        return client.get(SpecFactory.unauthenticatedRequestSpec(), BOOKING_PATH, queryParams);
    }

    public Response getBooking(int id) {
        return client.get(SpecFactory.unauthenticatedRequestSpec(), BOOKING_PATH + "/" + id);
    }

    public Response getBooking(String rawId) {
        return client.get(SpecFactory.unauthenticatedRequestSpec(), BOOKING_PATH + "/" + rawId);
    }

    public Response getBookingXml(int id, String acceptHeader) {
        return client.get(SpecFactory.rawRequestSpec(null, null, acceptHeader, false), BOOKING_PATH + "/" + id);
    }

    public Response getBookingRaw(int id, Map<String, String> headers, String acceptHeader) {
        return client.get(SpecFactory.rawRequestSpec(headers, null, acceptHeader, false), BOOKING_PATH + "/" + id);
    }

    public Response createBooking(Object payload) {
        return client.post(SpecFactory.unauthenticatedRequestSpec(), BOOKING_PATH, payload);
    }

    public Response createBookingRaw(Map<String, String> headers, String contentType, String accept, Object body) {
        return client.post(SpecFactory.rawRequestSpec(headers, contentType, accept, false), BOOKING_PATH, body);
    }

    public Response updateBooking(int id, Object payload) {
        return client.put(SpecFactory.defaultRequestSpec(), BOOKING_PATH + "/" + id, payload);
    }

    public Response updateBooking(String rawId, Object payload) {
        return client.put(SpecFactory.defaultRequestSpec(), BOOKING_PATH + "/" + rawId, payload);
    }

    public Response updateBookingWithHeaders(int id, Map<String, String> headers, Object payload) {
        return client.put(SpecFactory.requestSpec(headers), BOOKING_PATH + "/" + id, payload);
    }

    public Response updateBookingUnauthenticated(int id, Map<String, String> headers, Object payload) {
        return client.put(SpecFactory.unauthenticatedRequestSpec(headers), BOOKING_PATH + "/" + id, payload);
    }

    public Response updateBookingRaw(int id, Map<String, String> headers, String contentType,
                                   String accept, Object body, boolean includeAuth) {
        return client.put(SpecFactory.rawRequestSpec(headers, contentType, accept, includeAuth),
                BOOKING_PATH + "/" + id, body);
    }

    public Response partialUpdateBooking(int id, Object payload) {
        return client.patch(SpecFactory.defaultRequestSpec(), BOOKING_PATH + "/" + id, payload);
    }

    public Response partialUpdateBooking(String rawId, Object payload) {
        return client.patch(SpecFactory.defaultRequestSpec(), BOOKING_PATH + "/" + rawId, payload);
    }

    public Response partialUpdateBookingWithHeaders(int id, Map<String, String> headers, Object payload) {
        return client.patch(SpecFactory.requestSpec(headers), BOOKING_PATH + "/" + id, payload);
    }

    public Response partialUpdateBookingUnauthenticated(int id, Map<String, String> headers, Object payload) {
        return client.patch(SpecFactory.unauthenticatedRequestSpec(headers), BOOKING_PATH + "/" + id, payload);
    }

    public Response partialUpdateBookingRaw(int id, Map<String, String> headers, String contentType,
                                          String accept, Object body, boolean includeAuth) {
        return client.patch(SpecFactory.rawRequestSpec(headers, contentType, accept, includeAuth),
                BOOKING_PATH + "/" + id, body);
    }

    public Response deleteBooking(int id) {
        return client.delete(SpecFactory.defaultRequestSpec(), BOOKING_PATH + "/" + id);
    }

    public Response deleteBooking(String rawId) {
        return client.delete(SpecFactory.defaultRequestSpec(), BOOKING_PATH + "/" + rawId);
    }

    public Response deleteBookingWithHeaders(int id, Map<String, String> headers) {
        return client.delete(SpecFactory.requestSpec(headers), BOOKING_PATH + "/" + id);
    }

    public Response deleteBookingUnauthenticated(int id, Map<String, String> headers) {
        return client.delete(SpecFactory.unauthenticatedRequestSpec(headers), BOOKING_PATH + "/" + id);
    }
}
