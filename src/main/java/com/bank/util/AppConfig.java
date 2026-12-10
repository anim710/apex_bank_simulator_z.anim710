package com.bank.util;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Settings read from app.properties at startup. If anything is missing the app stops with a clear message,
 * instead of failing later in a confusing way.
 */
public record AppConfig(String dbUrl, String dbUser, String dbPassword, String adminEmail, String adminPin,
                        String aiApiKey, String aiModel) {

    public static final Path FILE = Path.of("app.properties");
    public static final String DEFAULT_AI_MODEL = "gemini-3.5-flash-lite";

    public static AppConfig load() throws IOException {
        if (!Files.exists(FILE)) {
            throw new IllegalStateException("app.properties is missing. Copy app.properties.example to "
                    + "app.properties and fill in your MySQL password and admin PIN.");
        }
        Properties properties = new Properties();
        try (Reader reader = Files.newBufferedReader(FILE)) {
            properties.load(reader);
        }
        return new AppConfig(
                required(properties, "db.url"),
                required(properties, "db.user"),
                present(properties, "db.password"),
                required(properties, "admin.email"),
                required(properties, "admin.pin"),
                properties.getProperty("ai.api.key", "").trim(),
                properties.getProperty("ai.model", DEFAULT_AI_MODEL).trim());
    }

    /** AI features are optional: they are switched on only when an API key is set. */
    public boolean aiEnabled() {
        return !aiApiKey.isEmpty() && !aiModel.isEmpty();
    }

    /** The key must exist and have a value. */
    private static String required(Properties properties, String key) {
        String value = present(properties, key);
        if (value.isBlank()) {
            throw new IllegalStateException("app.properties: '" + key + "' has no value");
        }
        return value.trim();
    }

    /** The key must exist, but may be empty (a local MySQL root user can have no password). */
    private static String present(Properties properties, String key) {
        String value = properties.getProperty(key);
        if (value == null) {
            throw new IllegalStateException("app.properties: '" + key + "' is missing");
        }
        return value;
    }
}
