package com.herokuapp.restfulbooker.utils;

import io.restassured.response.Response;

import java.util.function.Supplier;

/**
 * Retry helper with linear/exponential backoff for transient 5xx responses.
 */
public final class RetryUtils {

    private RetryUtils() {
    }

    public static Response executeWithRetry(Supplier<Response> action, int maxAttempts, long initialDelayMs) {
        Response lastResponse = null;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            lastResponse = action.get();
            if (lastResponse.statusCode() < 500 || attempt == maxAttempts) {
                return lastResponse;
            }
            try {
                Thread.sleep(initialDelayMs * attempt);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return lastResponse;
            }
        }
        return lastResponse;
    }
}
