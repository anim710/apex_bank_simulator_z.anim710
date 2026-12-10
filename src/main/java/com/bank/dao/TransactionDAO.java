package com.bank.dao;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;

import com.bank.model.Transaction;
import com.bank.model.TransactionType;

public interface TransactionDAO {

    void save(Connection conn, Transaction transaction) throws SQLException;

    /** Newest first. */
    List<Transaction> findRecent(Connection conn, String accountNumber, int limit) throws SQLException;

    /**
     * Oldest first, from fromUtc (included) up to toUtc (not included).
     *
     * @param typeOrNull only this type, or null for every type
     */
    List<Transaction> search(Connection conn, String accountNumber, LocalDateTime fromUtc, LocalDateTime toUtc,
                             TransactionType typeOrNull) throws SQLException;

    /** Money taken out of the account (withdrawals and outgoing transfers) since the given time. */
    BigDecimal sumOutgoingSince(Connection conn, String accountNumber, LocalDateTime sinceUtc) throws SQLException;

    int countWithdrawalsSince(Connection conn, String accountNumber, LocalDateTime sinceUtc) throws SQLException;
}
