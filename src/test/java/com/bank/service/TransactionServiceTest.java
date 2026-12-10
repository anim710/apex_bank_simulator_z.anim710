package com.bank.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.bank.dao.DatabaseTestSupport;
import com.bank.exception.AccountNotFoundException;
import com.bank.exception.InsufficientFundsException;
import com.bank.exception.PermissionDeniedException;
import com.bank.exception.ValidationException;
import com.bank.exception.WithdrawLimitExceededException;
import com.bank.model.Account;
import com.bank.model.AccountType;
import com.bank.model.Customer;
import com.bank.model.Transaction;
import com.bank.model.TransactionType;
import com.bank.model.User;
import com.bank.observer.NotificationCenter;

class TransactionServiceTest extends DatabaseTestSupport {

    private TransactionService transactions;
    private User alice;
    private User bob;

    @BeforeEach
    void setUp() throws Exception {
        transactions = transactionService(new NotificationCenter());
        alice = customer("alice@example.com");
        bob = customer("bob@example.com");
    }

    @Test
    void depositAndWithdrawChangeTheBalanceAndTheHistory() throws Exception {
        createAccount(AccountType.SAVINGS, alice.getId(), "1000000001", "100.00");

        transactions.deposit(alice, "1000000001", money("50.00"));
        Account after = transactions.withdraw(alice, "1000000001", money("30.00"));

        assertEquals(money("120.00"), after.getBalance());
        assertEquals(money("120.00"), balanceOf("1000000001"));
        List<Transaction> history = transactions.recentTransactions(alice, "1000000001", 10);
        assertEquals(TransactionType.WITHDRAW, history.get(0).type());
        assertEquals(money("120.00"), history.get(0).balanceAfter());
        assertEquals(TransactionType.DEPOSIT, history.get(1).type());
    }

    @Test
    void dailyLimitCountsEarlierWithdrawalsAndTransfersToday() throws Exception {
        createAccount(AccountType.SAVINGS, alice.getId(), "1000000001", "100000.00");
        createAccount(AccountType.CURRENT, bob.getId(), "2000000001", "0.00");

        transactions.withdraw(alice, "1000000001", money("30000.00"));
        transactions.transfer(alice, "1000000001", "2000000001", money("15000.00"));

        assertThrows(WithdrawLimitExceededException.class,
                () -> transactions.withdraw(alice, "1000000001", money("5000.01")));
        transactions.withdraw(alice, "1000000001", money("5000.00"));
    }

    @Test
    void nobodyCanUseSomeoneElsesAccount() throws Exception {
        createAccount(AccountType.SAVINGS, alice.getId(), "1000000001", "100.00");

        assertThrows(PermissionDeniedException.class,
                () -> transactions.withdraw(bob, "1000000001", money("10.00")));
        assertThrows(PermissionDeniedException.class,
                () -> transactions.recentTransactions(bob, "1000000001", 5));
        assertEquals(money("100.00"), balanceOf("1000000001"));
    }

    @Test
    void transferMovesMoneyAndWritesOneHistoryLinePerAccount() throws Exception {
        createAccount(AccountType.SAVINGS, alice.getId(), "1000000001", "1000.00");
        createAccount(AccountType.CURRENT, bob.getId(), "2000000001", "0.00");

        transactions.transfer(alice, "1000000001", " 2000000001 ", money("250.00"));

        assertEquals(money("750.00"), balanceOf("1000000001"));
        assertEquals(money("250.00"), balanceOf("2000000001"));
        Transaction aliceSide = transactions.recentTransactions(alice, "1000000001", 1).get(0);
        Transaction bobSide = transactions.recentTransactions(bob, "2000000001", 1).get(0);
        assertTrue(aliceSide.isDebit());
        assertEquals(money("750.00"), aliceSide.balanceAfter());
        assertEquals(money("250.00"), bobSide.balanceAfter());
    }

    @Test
    void aFailedTransferChangesNothing() throws Exception {
        createAccount(AccountType.SAVINGS, alice.getId(), "1000000001", "1000.00");
        createAccount(AccountType.FIXED_DEPOSIT, bob.getId(), "2000000001", "5000.00");

        // A fixed deposit can't receive money, so the whole transfer must be rolled back.
        assertThrows(ValidationException.class,
                () -> transactions.transfer(alice, "1000000001", "2000000001", money("100.00")));

        assertEquals(money("1000.00"), balanceOf("1000000001"));
        assertEquals(money("5000.00"), balanceOf("2000000001"));
        assertEquals(0, transactions.recentTransactions(alice, "1000000001", 10).size());
    }

    @Test
    void transferToAnUnknownOrTheSameAccountFails() throws Exception {
        createAccount(AccountType.SAVINGS, alice.getId(), "1000000001", "1000.00");

        assertThrows(AccountNotFoundException.class,
                () -> transactions.transfer(alice, "1000000001", "9999999999", money("1.00")));
        assertThrows(ValidationException.class,
                () -> transactions.transfer(alice, "1000000001", "1000000001", money("1.00")));
    }

    @Test
    void earlyFixedDepositWithdrawalChargesThePenalty() throws Exception {
        createAccount(AccountType.FIXED_DEPOSIT, alice.getId(), "1000000001", "10000.00");

        Account after = transactions.withdraw(alice, "1000000001", money("1000.00"));

        // 10000 - 1000 - 2% penalty (20)
        assertEquals(money("8980.00"), after.getBalance());
        Transaction fee = transactions.recentTransactions(alice, "1000000001", 1).get(0);
        assertEquals(TransactionType.FEE, fee.type());
        assertEquals(money("20.00"), fee.amount());
    }

    @Test
    void manyTransfersAtTheSameTimeNeverLoseOrCreateMoney() throws Exception {
        createAccount(AccountType.CURRENT, alice.getId(), "1000000001", "10000.00");
        createAccount(AccountType.CURRENT, alice.getId(), "1000000002", "10000.00");
        int threads = 8;
        int transfersPerThread = 25;
        ConcurrentLinkedQueue<Throwable> errors = new ConcurrentLinkedQueue<>();

        ExecutorService pool = Executors.newFixedThreadPool(threads);
        List<Future<?>> jobs = new ArrayList<>();
        for (int t = 0; t < threads; t++) {
            // Half the threads send A->B and half B->A: the classic setup for a deadlock.
            boolean aToB = t % 2 == 0;
            jobs.add(pool.submit(() -> {
                for (int i = 0; i < transfersPerThread; i++) {
                    try {
                        transactions.transfer(alice, aToB ? "1000000001" : "1000000002",
                                aToB ? "1000000002" : "1000000001", money("7.00"));
                    } catch (Exception e) {
                        errors.add(e);
                    }
                }
            }));
        }
        for (Future<?> job : jobs) {
            job.get(2, TimeUnit.MINUTES);
        }
        pool.shutdown();

        assertTrue(errors.isEmpty(), "Transfers failed: " + errors);
        assertEquals(money("20000.00"), balanceOf("1000000001").add(balanceOf("1000000002")));
        int expectedRows = threads * transfersPerThread;
        assertEquals(expectedRows, transactions.recentTransactions(alice, "1000000001", 1000).size());
    }

    @Test
    void manyWithdrawalsAtTheSameTimeNeverOverdraw() throws Exception {
        createAccount(AccountType.SAVINGS, alice.getId(), "1000000001", "1000.00");
        int attempts = 20;
        AtomicInteger succeeded = new AtomicInteger();
        AtomicInteger refused = new AtomicInteger();
        ConcurrentLinkedQueue<Throwable> unexpected = new ConcurrentLinkedQueue<>();

        ExecutorService pool = Executors.newFixedThreadPool(attempts);
        List<Future<?>> jobs = new ArrayList<>();
        for (int i = 0; i < attempts; i++) {
            jobs.add(pool.submit(() -> {
                try {
                    transactions.withdraw(alice, "1000000001", money("100.00"));
                    succeeded.incrementAndGet();
                } catch (InsufficientFundsException e) {
                    refused.incrementAndGet();
                } catch (Exception e) {
                    unexpected.add(e);
                }
            }));
        }
        for (Future<?> job : jobs) {
            job.get(2, TimeUnit.MINUTES);
        }
        pool.shutdown();

        assertTrue(unexpected.isEmpty(), "Unexpected errors: " + unexpected);
        assertEquals(10, succeeded.get());
        assertEquals(10, refused.get());
        assertEquals(money("0.00"), balanceOf("1000000001"));
    }

    private static BigDecimal balanceOf(String number) throws Exception {
        return tx.inTransaction(conn -> accountDAO.findByNumber(conn, number)).orElseThrow().getBalance();
    }

    private static User customer(String email) throws Exception {
        long id = createCustomer(email);
        return new Customer(id, "Test User", email, "01700000000", null, FAKE_PIN_HASH, 0, false);
    }

    private static BigDecimal money(String value) {
        return new BigDecimal(value);
    }
}
