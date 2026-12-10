package com.bank.service;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.logging.Logger;

import com.bank.dao.AccountDAO;
import com.bank.dao.TransactionDAO;
import com.bank.exception.AccountNotFoundException;
import com.bank.exception.BankException;
import com.bank.exception.ValidationException;
import com.bank.model.Account;
import com.bank.model.Transaction;
import com.bank.model.TransactionType;
import com.bank.model.User;
import com.bank.observer.NotificationCenter;
import com.bank.util.MoneyUtil;
import com.bank.util.TimeUtil;
import com.bank.util.TransactionManager;

/**
 * Deposits, withdrawals and transfers.
 *
 * Thread safety: every operation runs in one database transaction and first LOCKS the account rows it
 * changes (SELECT ... FOR UPDATE). A second operation on the same account waits until the first one has
 * finished, so two people can never both spend the same money.
 */
public class TransactionService {

    private static final Logger LOG = Logger.getLogger(TransactionService.class.getName());

    private final TransactionManager tx;
    private final AccountDAO accountDAO;
    private final TransactionDAO transactionDAO;
    private final FraudDetectionService fraudDetection;
    private final NotificationCenter notifications;

    public TransactionService(TransactionManager tx, AccountDAO accountDAO, TransactionDAO transactionDAO,
                              FraudDetectionService fraudDetection, NotificationCenter notifications) {
        this.tx = tx;
        this.accountDAO = accountDAO;
        this.transactionDAO = transactionDAO;
        this.fraudDetection = fraudDetection;
        this.notifications = notifications;
    }

    /** @return the account with its new balance */
    public Account deposit(User user, String accountNumber, BigDecimal amount) throws BankException {
        MoneyUtil.requireValidAmount(amount);
        Account account = tx.inTransaction(conn -> {
            Account locked = lockOwnedAccount(conn, user, accountNumber);
            locked.deposit(amount);
            LocalDateTime now = TimeUtil.nowUtc();
            record(conn, locked, TransactionType.DEPOSIT, amount, null, accountNumber, now);
            accountDAO.updateBalance(conn, accountNumber, locked.getBalance());
            return locked;
        });
        LOG.info("Deposit of " + amount + " into " + accountNumber);
        notifications.publish(account, TransactionType.DEPOSIT, amount);
        return account;
    }

    /** @return the account with its new balance */
    public Account withdraw(User user, String accountNumber, BigDecimal amount) throws BankException {
        MoneyUtil.requireValidAmount(amount);
        Account account = tx.inTransaction(conn -> {
            Account locked = lockOwnedAccount(conn, user, accountNumber);
            BigDecimal penalty = locked.withdrawalPenalty(amount);
            locked.withdraw(amount, withdrawnToday(conn, accountNumber));
            LocalDateTime now = TimeUtil.nowUtc();
            record(conn, locked, TransactionType.WITHDRAW, amount, accountNumber, null, now);
            chargePenalty(conn, locked, penalty, now);
            accountDAO.updateBalance(conn, accountNumber, locked.getBalance());
            fraudDetection.check(conn, accountNumber, TransactionType.WITHDRAW, amount, now);
            return locked;
        });
        LOG.info("Withdrawal of " + amount + " from " + accountNumber);
        notifications.publish(account, TransactionType.WITHDRAW, amount);
        return account;
    }

    /** Moves money from one of the user's accounts to any other account. */
    public void transfer(User user, String fromNumber, String toNumber, BigDecimal amount) throws BankException {
        MoneyUtil.requireValidAmount(amount);
        if (fromNumber == null || toNumber == null || toNumber.isBlank()) {
            throw new ValidationException("Choose both accounts.");
        }
        String target = toNumber.trim();
        if (fromNumber.equals(target)) {
            throw new ValidationException("Choose two different accounts.");
        }

        Account sender = tx.inTransaction(conn -> {
            // Lock both accounts in a FIXED order: the smaller account number first. If transfers A->B and
            // B->A run at the same time, both lock A first, so they can never each hold one lock while
            // waiting forever for the other one (a "deadlock").
            boolean fromIsFirst = fromNumber.compareTo(target) < 0;
            Account first = lockAccount(conn, fromIsFirst ? fromNumber : target);
            Account second = lockAccount(conn, fromIsFirst ? target : fromNumber);
            Account from = fromIsFirst ? first : second;
            Account to = fromIsFirst ? second : first;
            AccessGuard.requireOwner(user, from);

            BigDecimal penalty = from.withdrawalPenalty(amount);
            from.withdraw(amount, withdrawnToday(conn, fromNumber));
            to.deposit(amount);

            LocalDateTime now = TimeUtil.nowUtc();
            record(conn, from, TransactionType.TRANSFER, amount, fromNumber, target, now);
            record(conn, to, TransactionType.TRANSFER, amount, fromNumber, target, now);
            chargePenalty(conn, from, penalty, now);
            accountDAO.updateBalance(conn, fromNumber, from.getBalance());
            accountDAO.updateBalance(conn, target, to.getBalance());
            fraudDetection.check(conn, fromNumber, TransactionType.TRANSFER, amount, now);
            return from;
        });
        LOG.info("Transfer of " + amount + " from " + fromNumber + " to " + target);
        notifications.publish(sender, TransactionType.TRANSFER, amount);
    }

    /** Newest first. Used for the mini statement. */
    public List<Transaction> recentTransactions(User user, String accountNumber, int limit) throws BankException {
        return tx.inTransaction(conn -> {
            Account account = accountDAO.findByNumber(conn, accountNumber)
                    .orElseThrow(() -> new AccountNotFoundException(accountNumber));
            AccessGuard.requireOwner(user, account);
            return transactionDAO.findRecent(conn, accountNumber, limit);
        });
    }

    /** Admin view of any account's latest rows, newest first. */
    public List<Transaction> recentTransactionsForAdmin(User admin, String accountNumber, int limit)
            throws BankException {
        AccessGuard.requireAdmin(admin);
        String number = accountNumber == null ? "" : accountNumber.trim();
        return tx.inTransaction(conn -> {
            accountDAO.findByNumber(conn, number).orElseThrow(() -> new AccountNotFoundException(number));
            return transactionDAO.findRecent(conn, number, limit);
        });
    }

    /**
     * Admin correction: undoes one row by writing a REVERSAL row that moves the same amount the other way.
     * A transfer is undone on both sides together. The original row stays in the history, and a row can only
     * be reversed once.
     */
    public void reverse(User admin, long transactionId) throws BankException {
        AccessGuard.requireAdmin(admin);
        tx.inTransaction(conn -> {
            Transaction original = transactionDAO.findById(conn, transactionId)
                    .orElseThrow(() -> new ValidationException("Transaction #" + transactionId + " does not exist."));
            if (original.type() == TransactionType.REVERSAL) {
                throw new ValidationException("A reversal cannot be reversed.");
            }
            List<Transaction> rows = new ArrayList<>(List.of(original));
            if (original.type() == TransactionType.TRANSFER) {
                rows.add(transactionDAO.findTransferPartner(conn, original).orElseThrow(() ->
                        new ValidationException("The other side of transfer #" + transactionId + " is missing.")));
            }
            // Same lock order as transfer(): smaller account number first, so the two can't deadlock.
            rows.sort(Comparator.comparing(Transaction::accountNumber));
            List<Account> accounts = new ArrayList<>();
            for (Transaction row : rows) {
                accounts.add(lockAccount(conn, row.accountNumber()));
            }
            for (Transaction row : rows) {
                if (transactionDAO.isReversed(conn, row.id())) {
                    throw new ValidationException("Transaction #" + row.id() + " was already reversed.");
                }
            }
            LocalDateTime now = TimeUtil.nowUtc();
            for (int i = 0; i < rows.size(); i++) {
                undo(conn, accounts.get(i), rows.get(i), now);
            }
            return null;
        });
        LOG.info("Admin id=" + admin.getId() + " reversed transaction #" + transactionId);
    }

    private void undo(Connection conn, Account account, Transaction row, LocalDateTime now)
            throws SQLException, BankException {
        if (row.isDebit()) {
            account.reverseOutgoing(row.amount());
        } else {
            account.reverseIncoming(row.amount());
        }
        // Swapping from and to makes the reversal show as money moving the other way.
        transactionDAO.saveReversal(conn, new Transaction(0, row.accountNumber(), TransactionType.REVERSAL,
                row.amount(), row.toAccount(), row.fromAccount(), account.getBalance(), now), row.id());
        accountDAO.updateBalance(conn, row.accountNumber(), account.getBalance());
    }

    private Account lockOwnedAccount(Connection conn, User user, String accountNumber)
            throws SQLException, BankException {
        Account account = lockAccount(conn, accountNumber);
        AccessGuard.requireOwner(user, account);
        return account;
    }

    private Account lockAccount(Connection conn, String accountNumber) throws SQLException, BankException {
        return accountDAO.findByNumberForUpdate(conn, accountNumber)
                .orElseThrow(() -> new AccountNotFoundException(accountNumber));
    }

    private BigDecimal withdrawnToday(Connection conn, String accountNumber) throws SQLException {
        return transactionDAO.sumOutgoingSince(conn, accountNumber, TimeUtil.startOfTodayUtc());
    }

    /** Early-withdrawal penalty (fixed deposits only). */
    private void chargePenalty(Connection conn, Account account, BigDecimal penalty, LocalDateTime now)
            throws SQLException {
        if (penalty.signum() > 0) {
            account.chargeFee(penalty);
            record(conn, account, TransactionType.FEE, penalty, account.getAccountNumber(), null, now);
        }
    }

    private void record(Connection conn, Account account, TransactionType type, BigDecimal amount,
                        String from, String to, LocalDateTime now) throws SQLException {
        transactionDAO.save(conn, new Transaction(0, account.getAccountNumber(), type, amount, from, to,
                account.getBalance(), now));
    }
}
