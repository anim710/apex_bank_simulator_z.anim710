package com.bank.service;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.logging.Logger;

import com.bank.dao.AccountDAO;
import com.bank.dao.TransactionDAO;
import com.bank.exception.AccountNotFoundException;
import com.bank.exception.BankException;
import com.bank.exception.PermissionDeniedException;
import com.bank.exception.ValidationException;
import com.bank.model.Account;
import com.bank.model.AccountStatus;
import com.bank.model.AccountType;
import com.bank.model.Role;
import com.bank.model.Transaction;
import com.bank.model.TransactionType;
import com.bank.model.User;
import com.bank.util.AccountFactory;
import com.bank.util.AccountNumberGenerator;
import com.bank.util.MoneyUtil;
import com.bank.util.TimeUtil;
import com.bank.util.TransactionManager;

/** Opening, closing, freezing and listing accounts. */
public class AccountService {

    private static final Logger LOG = Logger.getLogger(AccountService.class.getName());
    private static final int MAX_NUMBER_TRIES = 5;

    private final TransactionManager tx;
    private final AccountDAO accountDAO;
    private final TransactionDAO transactionDAO;

    public AccountService(TransactionManager tx, AccountDAO accountDAO, TransactionDAO transactionDAO) {
        this.tx = tx;
        this.accountDAO = accountDAO;
        this.transactionDAO = transactionDAO;
    }

    /**
     * Opens a new account for a customer. A fixed deposit needs money to start with;
     * the other types may start at zero.
     */
    public Account openAccount(User user, AccountType type, BigDecimal openingDeposit) throws BankException {
        if (user.getRole() != Role.CUSTOMER) {
            throw new PermissionDeniedException("Only customers can open accounts.");
        }
        if (type == null) {
            throw new ValidationException("Choose an account type.");
        }
        BigDecimal opening = openingDeposit == null ? BigDecimal.ZERO : openingDeposit;
        if (opening.signum() != 0 || type == AccountType.FIXED_DEPOSIT) {
            MoneyUtil.requireValidAmount(opening);
        }

        Account account = tx.inTransaction(conn -> {
            Account created = AccountFactory.create(type, newAccountNumber(conn), user.getId(), opening,
                    TimeUtil.nowUtc());
            accountDAO.save(conn, created);
            if (opening.signum() > 0) {
                transactionDAO.save(conn, new Transaction(0, created.getAccountNumber(), TransactionType.DEPOSIT,
                        opening, null, created.getAccountNumber(), created.getBalance(), created.getCreatedAt()));
            }
            return created;
        });
        LOG.info("Opened " + type + " account " + account.getAccountNumber() + " for user id=" + user.getId());
        return account;
    }

    public List<Account> myAccounts(User user) throws BankException {
        return tx.inTransaction(conn -> accountDAO.findByCustomer(conn, user.getId()));
    }

    public void closeAccount(User user, String accountNumber) throws BankException {
        tx.inTransaction(conn -> {
            Account account = lock(conn, accountNumber);
            AccessGuard.requireOwner(user, account);
            account.close();
            accountDAO.updateStatus(conn, accountNumber, account.getStatus());
            return null;
        });
        LOG.info("Closed account " + accountNumber);
    }

    public List<Account> allAccounts(User admin) throws BankException {
        AccessGuard.requireAdmin(admin);
        return tx.inTransaction(accountDAO::findAll);
    }

    public void freeze(User admin, String accountNumber) throws BankException {
        changeFrozen(admin, accountNumber, true);
    }

    public void unfreeze(User admin, String accountNumber) throws BankException {
        changeFrozen(admin, accountNumber, false);
    }

    /** All the money customers have in the bank. */
    public BigDecimal totalDeposits(User admin) throws BankException {
        AccessGuard.requireAdmin(admin);
        return tx.inTransaction(accountDAO::totalDeposits);
    }

    private void changeFrozen(User admin, String accountNumber, boolean frozen) throws BankException {
        AccessGuard.requireAdmin(admin);
        AccountStatus newStatus = tx.inTransaction(conn -> {
            Account account = lock(conn, accountNumber);
            if (frozen) {
                account.freeze();
            } else {
                account.unfreeze();
            }
            accountDAO.updateStatus(conn, accountNumber, account.getStatus());
            return account.getStatus();
        });
        LOG.info("Admin id=" + admin.getId() + " set account " + accountNumber + " to " + newStatus);
    }

    private Account lock(Connection conn, String accountNumber) throws SQLException, AccountNotFoundException {
        return accountDAO.findByNumberForUpdate(conn, accountNumber)
                .orElseThrow(() -> new AccountNotFoundException(accountNumber));
    }

    private String newAccountNumber(Connection conn) throws SQLException {
        for (int attempt = 0; attempt < MAX_NUMBER_TRIES; attempt++) {
            String candidate = AccountNumberGenerator.next();
            if (accountDAO.findByNumber(conn, candidate).isEmpty()) {
                return candidate;
            }
        }
        throw new IllegalStateException("Could not find a free account number after " + MAX_NUMBER_TRIES + " tries");
    }
}
