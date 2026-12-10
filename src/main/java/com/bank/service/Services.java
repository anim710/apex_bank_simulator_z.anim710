package com.bank.service;

import java.math.BigDecimal;

import com.bank.dao.AccountDAO;
import com.bank.dao.JdbcAccountDAO;
import com.bank.dao.JdbcCustomerDAO;
import com.bank.dao.JdbcFraudFlagDAO;
import com.bank.dao.JdbcInterestRunDAO;
import com.bank.dao.JdbcLoanDAO;
import com.bank.dao.JdbcTransactionDAO;
import com.bank.dao.TransactionDAO;
import com.bank.observer.LargeWithdrawalAlert;
import com.bank.observer.LowBalanceAlert;
import com.bank.observer.NotificationCenter;
import com.bank.util.DatabaseConnection;
import com.bank.util.TransactionManager;

/**
 * All services, built once at startup. Each service gets the DAOs it needs through its constructor
 * (dependency injection), so nothing hides a "new JdbcXxxDAO()" deep inside.
 */
public record Services(AuthService auth, AccountService accounts, TransactionService transactions,
                       InterestService interest, LoanService loans, ReportService reports,
                       FraudDetectionService fraud, NotificationCenter notifications) {

    public static final BigDecimal LOW_BALANCE_ALERT = new BigDecimal("1000.00");
    public static final BigDecimal LARGE_WITHDRAWAL_ALERT = new BigDecimal("50000.00");

    public static Services create(DatabaseConnection database) {
        TransactionManager tx = new TransactionManager(database);
        AccountDAO accountDAO = new JdbcAccountDAO();
        TransactionDAO transactionDAO = new JdbcTransactionDAO();

        NotificationCenter notifications = new NotificationCenter();
        notifications.subscribe(new LowBalanceAlert(LOW_BALANCE_ALERT, notifications::addAlert));
        notifications.subscribe(new LargeWithdrawalAlert(LARGE_WITHDRAWAL_ALERT, notifications::addAlert));

        FraudDetectionService fraud = new FraudDetectionService(tx, new JdbcFraudFlagDAO(), transactionDAO);
        return new Services(
                new AuthService(tx, new JdbcCustomerDAO()),
                new AccountService(tx, accountDAO, transactionDAO),
                new TransactionService(tx, accountDAO, transactionDAO, fraud, notifications),
                new InterestService(tx, accountDAO, transactionDAO, new JdbcInterestRunDAO()),
                new LoanService(tx, new JdbcLoanDAO(), accountDAO, transactionDAO),
                new ReportService(tx, accountDAO, transactionDAO),
                fraud,
                notifications);
    }
}
