package com.herokuapp.restfulbooker.utils;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;

/**
 * Jackson utility for JSON serialization, deserialization, and test data loading.
 */
public final class JsonUtils {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private JsonUtils() {
    }

    public static <T> T readResourceAs(String classpathResource, Class<T> type) {
        try (InputStream is = JsonUtils.class.getClassLoader().getResourceAsStream(classpathResource)) {
            if (is == null) {
                throw new IllegalArgumentException("Resource not found on classpath: " + classpathResource);
            }
            return MAPPER.readValue(is, type);
        } catch (IOException e) {
            throw new RuntimeException("Failed to deserialize resource: " + classpathResource, e);
        }
    }

    public static <T> T readResourceAs(String classpathResource, TypeReference<T> typeRef) {
        try (InputStream is = JsonUtils.class.getClassLoader().getResourceAsStream(classpathResource)) {
            if (is == null) {
                throw new IllegalArgumentException("Resource not found on classpath: " + classpathResource);
            }
            return MAPPER.readValue(is, typeRef);
        } catch (IOException e) {
            throw new RuntimeException("Failed to deserialize resource: " + classpathResource, e);
        }
    }

    public static String toJson(Object value) {
        try {
            return MAPPER.writeValueAsString(value);
        } catch (IOException e) {
            throw new RuntimeException("Failed to serialize object to JSON", e);
        }
    }
}
