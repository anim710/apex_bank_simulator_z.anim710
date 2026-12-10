package com.bank.service;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.logging.Logger;

import com.bank.dao.AccountDAO;
import com.bank.dao.InterestRunDAO;
import com.bank.dao.TransactionDAO;
import com.bank.exception.BankException;
import com.bank.exception.ValidationException;
import com.bank.model.Account;
import com.bank.model.Transaction;
import com.bank.model.TransactionType;
import com.bank.model.User;
import com.bank.util.TimeUtil;
import com.bank.util.TransactionManager;

/**
 * The monthly run: pays interest and charges monthly fees (low savings balance, overdraft use).
 * Safe to click twice: each month is recorded, and a second run for the same month is refused.
 */
public class InterestService {

    /** What one monthly run did. */
    public record Summary(int interestPayments, BigDecimal totalInterest, int fees, BigDecimal totalFees) {
    }

    private static final Logger LOG = Logger.getLogger(InterestService.class.getName());

    private final TransactionManager tx;
    private final AccountDAO accountDAO;
    private final TransactionDAO transactionDAO;
    private final InterestRunDAO interestRunDAO;

    public InterestService(TransactionManager tx, AccountDAO accountDAO, TransactionDAO transactionDAO,
                           InterestRunDAO interestRunDAO) {
        this.tx = tx;
        this.accountDAO = accountDAO;
        this.transactionDAO = transactionDAO;
        this.interestRunDAO = interestRunDAO;
    }

    public Summary applyMonthlyInterest(User admin, YearMonth month) throws BankException {
        AccessGuard.requireAdmin(admin);
        Summary summary = tx.inTransaction(conn -> {
            if (!interestRunDAO.tryRecord(conn, month)) {
                throw new ValidationException("Monthly interest for " + month + " was already applied.");
            }
            LocalDateTime now = TimeUtil.nowUtc();
            int interestPayments = 0;
            int fees = 0;
            BigDecimal totalInterest = BigDecimal.ZERO;
            BigDecimal totalFees = BigDecimal.ZERO;

            for (Account account : accountDAO.findAllActiveForUpdate(conn)) {
                // Both are worked out from the balance at the start of the run.
                BigDecimal interest = account.calculateInterest();
                BigDecimal penalty = account.monthlyPenalty();
                if (interest.signum() > 0) {
                    account.addInterest(interest);
                    save(conn, account, TransactionType.INTEREST, interest, null, account.getAccountNumber(), now);
                    interestPayments++;
                    totalInterest = totalInterest.add(interest);
                }
                if (penalty.signum() > 0) {
                    account.chargeFee(penalty);
                    save(conn, account, TransactionType.FEE, penalty, account.getAccountNumber(), null, now);
                    fees++;
                    totalFees = totalFees.add(penalty);
                }
                if (interest.signum() > 0 || penalty.signum() > 0) {
                    accountDAO.updateBalance(conn, account.getAccountNumber(), account.getBalance());
                }
            }
            return new Summary(interestPayments, totalInterest, fees, totalFees);
        });
        LOG.info("Monthly run for " + month + ": " + summary);
        return summary;
    }

    private void save(Connection conn, Account account, TransactionType type, BigDecimal amount,
                      String from, String to, LocalDateTime now) throws SQLException {
        transactionDAO.save(conn, new Transaction(0, account.getAccountNumber(), type, amount, from, to,
                account.getBalance(), now));
    }
}
