package com.herokuapp.restfulbooker.config;

import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;
import java.util.Properties;

/**
 * Loads environment-specific configuration with system property and environment variable overrides.
 */
public final class ConfigManager {

    private static final Properties PROPERTIES = new Properties();
    private static final String ENV = System.getProperty("env", "qa").trim().toLowerCase(Locale.ROOT);

    static {
        String resourcePath = "config/" + ENV + ".properties";
        try (InputStream is = ConfigManager.class.getClassLoader().getResourceAsStream(resourcePath)) {
            if (is == null) {
                throw new IllegalStateException("Configuration file not found on classpath: " + resourcePath);
            }
            PROPERTIES.load(is);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to load configuration from " + resourcePath, e);
        }
    }

    private ConfigManager() {
    }

    public static String getEnv() {
        return ENV;
    }

    /**
     * Resolves a configuration key using precedence:
     * 1. JVM System property (-Dkey=value)
     * 2. OS Environment variable (KEY_NAME)
     * 3. Properties file (config/<env>.properties)
     */
    public static String get(String key) {
        String sysProp = System.getProperty(key);
        if (sysProp != null && !sysProp.isBlank()) {
            return sysProp.trim();
        }
        String envVar = System.getenv(toEnvKey(key));
        if (envVar != null && !envVar.isBlank()) {
            return envVar.trim();
        }
        String fileProp = PROPERTIES.getProperty(key);
        return fileProp != null ? fileProp.trim() : null;
    }

    public static String get(String key, String defaultValue) {
        String value = get(key);
        return (value == null || value.isBlank()) ? defaultValue : value;
    }

    public static int getInt(String key, int defaultValue) {
        String value = get(key);
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        return Integer.parseInt(value);
    }

    public static boolean getBoolean(String key, boolean defaultValue) {
        String value = get(key);
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        return Boolean.parseBoolean(value);
    }

    private static String toEnvKey(String key) {
        return key.toUpperCase(Locale.ROOT).replace('.', '_').replace('-', '_');
    }
}
