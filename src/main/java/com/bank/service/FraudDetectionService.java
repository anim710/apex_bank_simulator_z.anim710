package com.bank.service;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.logging.Logger;

import com.bank.dao.FraudFlagDAO;
import com.bank.dao.TransactionDAO;
import com.bank.exception.BankException;
import com.bank.model.FraudFlag;
import com.bank.model.TransactionType;
import com.bank.model.User;
import com.bank.util.TransactionManager;

/**
 * Flags suspicious activity for an admin to review. Flags never block a transaction:
 * the customer's money still moves, and an admin can freeze the account if needed.
 */
public class FraudDetectionService {

    public static final BigDecimal LARGE_AMOUNT = new BigDecimal("100000.00");
    public static final int MAX_WITHDRAWALS_PER_MINUTE = 5;

    private static final Logger LOG = Logger.getLogger(FraudDetectionService.class.getName());

    private final TransactionManager tx;
    private final FraudFlagDAO fraudFlagDAO;
    private final TransactionDAO transactionDAO;

    public FraudDetectionService(TransactionManager tx, FraudFlagDAO fraudFlagDAO, TransactionDAO transactionDAO) {
        this.tx = tx;
        this.fraudFlagDAO = fraudFlagDAO;
        this.transactionDAO = transactionDAO;
    }

    /**
     * Checks money that just left an account. Runs inside the same database transaction as the
     * withdrawal or transfer, after its history line was saved.
     */
    void check(Connection conn, String accountNumber, TransactionType type, BigDecimal amount, LocalDateTime now)
            throws SQLException {
        if (amount.compareTo(LARGE_AMOUNT) >= 0) {
            flag(conn, accountNumber, "Large " + type.name().toLowerCase() + " of " + amount, now);
        }
        if (type == TransactionType.WITHDRAW) {
            int recentWithdrawals = transactionDAO.countWithdrawalsSince(conn, accountNumber, now.minusMinutes(1));
            if (recentWithdrawals > MAX_WITHDRAWALS_PER_MINUTE) {
                flag(conn, accountNumber, recentWithdrawals + " withdrawals within one minute", now);
            }
        }
    }

    public List<FraudFlag> recentFlags(User admin, int limit) throws BankException {
        AccessGuard.requireAdmin(admin);
        return tx.inTransaction(conn -> fraudFlagDAO.findRecent(conn, limit));
    }

    private void flag(Connection conn, String accountNumber, String reason, LocalDateTime now) throws SQLException {
        fraudFlagDAO.save(conn, new FraudFlag(0, accountNumber, reason, now));
        LOG.warning("Fraud flag on account " + accountNumber + ": " + reason);
    }
}
