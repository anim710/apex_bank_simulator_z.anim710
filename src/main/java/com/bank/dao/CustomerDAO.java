package com.bank.dao;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

import com.bank.model.User;

/** Reads and writes users (customers and admins) in the customers table. */
public interface CustomerDAO {

    /** Saves a new user and returns the id the database gave it. */
    long save(Connection conn, User user) throws SQLException;

    Optional<User> findById(Connection conn, long id) throws SQLException;

    Optional<User> findByEmail(Connection conn, String email) throws SQLException;

    List<User> findAll(Connection conn) throws SQLException;

    void updateLoginState(Connection conn, long id, int failedAttempts, boolean locked) throws SQLException;

    void updatePinHash(Connection conn, long id, String pinHash) throws SQLException;

    boolean adminExists(Connection conn) throws SQLException;
}
