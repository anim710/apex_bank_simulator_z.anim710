package com.bank.util;

import java.sql.Connection;
import java.sql.SQLException;

import com.bank.exception.BankException;
import com.bank.exception.DataAccessException;

/**
 * Runs a piece of database work as one all-or-nothing unit.
 *
 * If the work finishes, everything is saved (commit). If anything throws, nothing is saved (rollback).
 * Example: in a transfer, the money must leave one account AND arrive in the other, or neither happens.
 */
public class TransactionManager {

    /** A piece of work that uses one database connection. */
    @FunctionalInterface
    public interface SqlWork<T> {
        T run(Connection conn) throws SQLException, BankException;
    }

    private final DatabaseConnection database;

    public TransactionManager(DatabaseConnection database) {
        this.database = database;
    }

    public <T> T inTransaction(SqlWork<T> work) throws BankException {
        try (Connection conn = database.getConnection()) {
            conn.setAutoCommit(false);
            try {
                T result = work.run(conn);
                conn.commit();
                return result;
            } catch (Exception e) {
                rollback(conn, e);
                throw e;
            }
        } catch (SQLException e) {
            throw new DataAccessException("Database error: " + e.getMessage(), e);
        }
    }

    private static void rollback(Connection conn, Exception cause) {
        try {
            conn.rollback();
        } catch (SQLException rollbackError) {
            cause.addSuppressed(rollbackError);
        }
    }
}
