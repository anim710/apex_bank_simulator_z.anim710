package com.bank.dao;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

import com.bank.model.Account;
import com.bank.model.AccountStatus;

public interface AccountDAO {

    void save(Connection conn, Account account) throws SQLException;

    Optional<Account> findByNumber(Connection conn, String accountNumber) throws SQLException;

    /**
     * Like findByNumber, but also locks the row until the transaction ends, so no other
     * transaction can change this balance at the same time.
     */
    Optional<Account> findByNumberForUpdate(Connection conn, String accountNumber) throws SQLException;

    List<Account> findByCustomer(Connection conn, long customerId) throws SQLException;

    List<Account> findAll(Connection conn) throws SQLException;

    /** All active accounts, locked, in account-number order (same lock order as transfers). */
    List<Account> findAllActiveForUpdate(Connection conn) throws SQLException;

    void updateBalance(Connection conn, String accountNumber, BigDecimal balance) throws SQLException;

    void updateStatus(Connection conn, String accountNumber, AccountStatus status) throws SQLException;

    /** Sum of all positive balances in accounts that are not closed. */
    BigDecimal totalDeposits(Connection conn) throws SQLException;
}
