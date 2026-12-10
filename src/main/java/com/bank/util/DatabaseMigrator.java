package com.bank.util;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Logger;

import com.bank.exception.DataAccessException;

/**
 * Creates and updates the database tables at startup.
 *
 * Each file in MIGRATIONS runs once, in order, and is then recorded in the schema_version table.
 * To change the schema later, add a new file (V2__...) to the end of the list; never edit an old one.
 */
public class DatabaseMigrator {

    private static final Logger LOG = Logger.getLogger(DatabaseMigrator.class.getName());
    private static final String FOLDER = "/db/migration/";
    private static final List<String> MIGRATIONS = List.of("V1__create_tables.sql", "V2__nid_and_reversals.sql");

    private final DatabaseConnection database;

    public DatabaseMigrator(DatabaseConnection database) {
        this.database = database;
    }

    public void migrate() {
        try (Connection conn = database.getConnection(); Statement statement = conn.createStatement()) {
            statement.execute("CREATE TABLE IF NOT EXISTS schema_version ("
                    + "version VARCHAR(100) PRIMARY KEY, applied_at DATETIME(3) NOT NULL)");
            for (String migration : MIGRATIONS) {
                if (!isApplied(conn, migration)) {
                    // MySQL can't roll back CREATE TABLE, so a migration that fails halfway must be fixed by hand.
                    for (String sql : readStatements(migration)) {
                        statement.execute(sql);
                    }
                    markApplied(conn, migration);
                    LOG.info("Applied database migration " + migration);
                }
            }
        } catch (SQLException | IOException e) {
            throw new DataAccessException("Could not create or update the database tables: " + e.getMessage(), e);
        }
    }

    private static boolean isApplied(Connection conn, String migration) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT 1 FROM schema_version WHERE version = ?")) {
            ps.setString(1, migration);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    private static void markApplied(Connection conn, String migration) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO schema_version (version, applied_at) VALUES (?, ?)")) {
            ps.setString(1, migration);
            ps.setObject(2, TimeUtil.nowUtc());
            ps.executeUpdate();
        }
    }

    /** Reads a .sql file and splits it into single statements. Lines starting with -- are comments. */
    private static List<String> readStatements(String migration) throws IOException {
        try (InputStream in = DatabaseMigrator.class.getResourceAsStream(FOLDER + migration)) {
            if (in == null) {
                throw new IOException("Migration file not found: " + migration);
            }
            StringBuilder sql = new StringBuilder();
            for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
                if (!line.trim().startsWith("--")) {
                    sql.append(line).append('\n');
                }
            }
            List<String> statements = new ArrayList<>();
            for (String part : sql.toString().split(";")) {
                if (!part.isBlank()) {
                    statements.add(part.trim());
                }
            }
            return statements;
        }
    }
}
