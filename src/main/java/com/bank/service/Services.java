package com.bank.service;

import com.bank.dao.AccountDAO;
import com.bank.dao.JdbcAccountDAO;
import com.bank.dao.JdbcCustomerDAO;
import com.bank.dao.JdbcTransactionDAO;
import com.bank.dao.TransactionDAO;
import com.bank.util.DatabaseConnection;
import com.bank.util.TransactionManager;

/**
 * All services, built once at startup. Each service gets the DAOs it needs through its constructor
 * (dependency injection), so nothing hides a "new JdbcXxxDAO()" deep inside.
 */
public record Services(AuthService auth, AccountService accounts, TransactionService transactions) {

    public static Services create(DatabaseConnection database) {
        TransactionManager tx = new TransactionManager(database);
        AccountDAO accountDAO = new JdbcAccountDAO();
        TransactionDAO transactionDAO = new JdbcTransactionDAO();
        return new Services(
                new AuthService(tx, new JdbcCustomerDAO()),
                new AccountService(tx, accountDAO, transactionDAO),
                new TransactionService(tx, accountDAO, transactionDAO));
    }
}
