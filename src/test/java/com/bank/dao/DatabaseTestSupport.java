package com.bank.dao;

import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.mysql.MySQLContainer;

import com.bank.exception.BankException;
import com.bank.model.Account;
import com.bank.model.AccountType;
import com.bank.model.Customer;
import com.bank.observer.NotificationCenter;
import com.bank.service.FraudDetectionService;
import com.bank.service.TransactionService;
import com.bank.util.AccountFactory;
import com.bank.util.DatabaseConnection;
import com.bank.util.DatabaseMigrator;
import com.bank.util.TimeUtil;
import com.bank.util.TransactionManager;

/**
 * Base class for tests that need a real MySQL database.
 *
 * One throwaway MySQL 8 container (via Docker) is started for the whole test run, and every table is
 * emptied before each test, so tests never affect each other. Without Docker these tests are skipped.
 */
public abstract class DatabaseTestSupport {

    private static final List<String> TABLES =
            List.of("fraud_flags", "loans", "transactions", "accounts", "customers", "interest_runs");

    /** Any 60-character string fits the pin_hash column; DAO tests don't check PINs. */
    protected static final String FAKE_PIN_HASH = "x".repeat(60);

    private static MySQLContainer mysql;

    protected static TransactionManager tx;
    protected static final CustomerDAO customerDAO = new JdbcCustomerDAO();
    protected static final AccountDAO accountDAO = new JdbcAccountDAO();
    protected static final TransactionDAO transactionDAO = new JdbcTransactionDAO();
    protected static final LoanDAO loanDAO = new JdbcLoanDAO();
    protected static final FraudFlagDAO fraudFlagDAO = new JdbcFraudFlagDAO();
    protected static final InterestRunDAO interestRunDAO = new JdbcInterestRunDAO();

    @BeforeAll
    static synchronized void startDatabase() {
        assumeTrue(DockerClientFactory.instance().isDockerAvailable(), "Docker is not running: skipping database tests");
        if (mysql == null) {
            mysql = new MySQLContainer("mysql:8.0");
            mysql.start();
            DatabaseConnection.configure(mysql.getJdbcUrl(), mysql.getUsername(), mysql.getPassword());
            new DatabaseMigrator(DatabaseConnection.getInstance()).migrate();
        }
        tx = new TransactionManager(DatabaseConnection.getInstance());
    }

    @BeforeEach
    void emptyAllTables() throws SQLException {
        try (Connection conn = DatabaseConnection.getInstance().getConnection();
             Statement statement = conn.createStatement()) {
            statement.execute("SET FOREIGN_KEY_CHECKS = 0");
            for (String table : TABLES) {
                statement.execute("TRUNCATE TABLE " + table);
            }
            statement.execute("SET FOREIGN_KEY_CHECKS = 1");
        }
    }

    /** A real TransactionService wired like the app does it, with the given notification center. */
    protected static TransactionService transactionService(NotificationCenter notifications) {
        return new TransactionService(tx, accountDAO, transactionDAO,
                new FraudDetectionService(tx, fraudFlagDAO, transactionDAO), notifications);
    }

    protected static long createCustomer(String email) throws BankException {
        Customer customer = new Customer(0, "Test User", email, "01700000000", null, FAKE_PIN_HASH, 0, false);
        return tx.inTransaction(conn -> customerDAO.save(conn, customer));
    }

    protected static Account createAccount(AccountType type, long customerId, String number, String balance)
            throws BankException {
        Account account = AccountFactory.create(type, number, customerId, new BigDecimal(balance), TimeUtil.nowUtc());
        tx.inTransaction(conn -> {
            accountDAO.save(conn, account);
            return null;
        });
        return account;
    }
}
