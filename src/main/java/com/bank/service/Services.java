package com.bank.service;

import com.bank.dao.JdbcCustomerDAO;
import com.bank.util.DatabaseConnection;
import com.bank.util.TransactionManager;

/**
 * All services, built once at startup. Each service gets the DAOs it needs through its constructor
 * (dependency injection), so nothing hides a "new JdbcXxxDAO()" deep inside.
 */
public record Services(AuthService auth) {

    public static Services create(DatabaseConnection database) {
        TransactionManager tx = new TransactionManager(database);
        return new Services(new AuthService(tx, new JdbcCustomerDAO()));
    }
}
