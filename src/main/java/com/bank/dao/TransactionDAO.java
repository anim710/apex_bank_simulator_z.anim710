package com.bank.dao;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import com.bank.model.Transaction;
import com.bank.model.TransactionType;

public interface TransactionDAO {

    void save(Connection conn, Transaction transaction) throws SQLException;

    /** Saves a REVERSAL row that undoes the row with id reversesId. */
    void saveReversal(Connection conn, Transaction reversal, long reversesId) throws SQLException;

    Optional<Transaction> findById(Connection conn, long id) throws SQLException;

    /** The other side of a transfer: a transfer writes one row for the sender, then one for the receiver. */
    Optional<Transaction> findTransferPartner(Connection conn, Transaction transfer) throws SQLException;

    boolean isReversed(Connection conn, long id) throws SQLException;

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
