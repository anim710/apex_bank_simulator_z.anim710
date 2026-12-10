package com.bank.util;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

/**
 * Singleton pattern: the one place that knows how to reach the database.
 *
 * Each call to getConnection() opens a fresh connection; the caller closes it
 * (try-with-resources). For a desktop app this is simple and fast enough.
 */
public final class DatabaseConnection {

    private static DatabaseConnection instance;

    private final String url;
    private final String user;
    private final String password;

    private DatabaseConnection(String url, String user, String password) {
        this.url = url;
        this.user = user;
        this.password = password;
    }

    /** Called once at startup (and by tests, to point at a test database). */
    public static synchronized void configure(String url, String user, String password) {
        instance = new DatabaseConnection(url, user, password);
    }

    public static synchronized DatabaseConnection getInstance() {
        if (instance == null) {
            throw new IllegalStateException("DatabaseConnection.configure(...) must be called first");
        }
        return instance;
    }

    public Connection getConnection() throws SQLException {
        return DriverManager.getConnection(url, user, password);
    }
}
