package com.bank.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.bank.dao.DatabaseTestSupport;
import com.bank.exception.InsufficientFundsException;
import com.bank.exception.PermissionDeniedException;
import com.bank.exception.ValidationException;
import com.bank.model.AccountType;
import com.bank.model.Admin;
import com.bank.model.Customer;
import com.bank.model.Transaction;
import com.bank.model.TransactionType;
import com.bank.model.User;
import com.bank.observer.NotificationCenter;

/** An admin undoing a transaction with a REVERSAL row. */
class ReversalTest extends DatabaseTestSupport {

    private static final String ALICE_ACCOUNT = "1000000001";
    private static final String BOB_ACCOUNT = "1000000002";

    private TransactionService transactions;
    private User alice;
    private User admin;

    @BeforeEach
    void setUp() throws Exception {
        transactions = transactionService(new NotificationCenter());
        alice = customer("alice@example.com");
        admin = new Admin(0, "Admin", "admin@example.com", "0000000", FAKE_PIN_HASH, 0, false);
        createAccount(AccountType.CURRENT, alice.getId(), ALICE_ACCOUNT, "1000.00");
    }

    @Test
    void reversingADepositTakesTheMoneyBackOut() throws Exception {
        transactions.deposit(alice, ALICE_ACCOUNT, money("250.00"));
        Transaction deposit = latest(ALICE_ACCOUNT);

        transactions.reverse(admin, deposit.id());

        assertEquals(money("1000.00"), balanceOf(ALICE_ACCOUNT));
        Transaction reversal = latest(ALICE_ACCOUNT);
        assertEquals(TransactionType.REVERSAL, reversal.type());
        assertTrue(reversal.isDebit());
        assertEquals(money("250.00"), reversal.amount());
        assertEquals(money("1000.00"), reversal.balanceAfter());
    }

    @Test
    void reversingAWithdrawalGivesTheMoneyBack() throws Exception {
        transactions.withdraw(alice, ALICE_ACCOUNT, money("400.00"));

        transactions.reverse(admin, latest(ALICE_ACCOUNT).id());

        assertEquals(money("1000.00"), balanceOf(ALICE_ACCOUNT));
        assertFalse(latest(ALICE_ACCOUNT).isDebit());
    }

    @Test
    void reversingEitherSideOfATransferUndoesBothSides() throws Exception {
        User bob = customer("bob@example.com");
        createAccount(AccountType.CURRENT, bob.getId(), BOB_ACCOUNT, "0.00");
        transactions.transfer(alice, ALICE_ACCOUNT, BOB_ACCOUNT, money("300.00"));

        transactions.reverse(admin, latest(BOB_ACCOUNT).id());

        assertEquals(money("1000.00"), balanceOf(ALICE_ACCOUNT));
        assertEquals(money("0.00"), balanceOf(BOB_ACCOUNT));
        assertEquals(TransactionType.REVERSAL, latest(ALICE_ACCOUNT).type());
        assertEquals(TransactionType.REVERSAL, latest(BOB_ACCOUNT).type());
    }

    @Test
    void aRowCanOnlyBeReversedOnce() throws Exception {
        transactions.deposit(alice, ALICE_ACCOUNT, money("50.00"));
        long depositId = latest(ALICE_ACCOUNT).id();
        transactions.reverse(admin, depositId);

        assertThrows(ValidationException.class, () -> transactions.reverse(admin, depositId));
        assertEquals(money("1000.00"), balanceOf(ALICE_ACCOUNT));
    }

    @Test
    void aReversalCannotItselfBeReversed() throws Exception {
        transactions.deposit(alice, ALICE_ACCOUNT, money("50.00"));
        transactions.reverse(admin, latest(ALICE_ACCOUNT).id());

        long reversalId = latest(ALICE_ACCOUNT).id();
        assertThrows(ValidationException.class, () -> transactions.reverse(admin, reversalId));
    }

    @Test
    void aDepositThatWasAlreadySpentCannotBeReversed() throws Exception {
        transactions.deposit(alice, ALICE_ACCOUNT, money("500.00"));
        long depositId = latest(ALICE_ACCOUNT).id();
        transactions.withdraw(alice, ALICE_ACCOUNT, money("1200.00"));

        assertThrows(InsufficientFundsException.class, () -> transactions.reverse(admin, depositId));
        assertEquals(money("300.00"), balanceOf(ALICE_ACCOUNT));
    }

    @Test
    void onlyAnAdminCanReverse() throws Exception {
        transactions.deposit(alice, ALICE_ACCOUNT, money("50.00"));
        long depositId = latest(ALICE_ACCOUNT).id();

        assertThrows(PermissionDeniedException.class, () -> transactions.reverse(alice, depositId));
        assertThrows(PermissionDeniedException.class,
                () -> transactions.recentTransactionsForAdmin(alice, ALICE_ACCOUNT, 10));
    }

    @Test
    void unknownTransactionIsRejected() {
        assertThrows(ValidationException.class, () -> transactions.reverse(admin, 999_999));
    }

    private Transaction latest(String accountNumber) throws Exception {
        List<Transaction> rows = transactions.recentTransactionsForAdmin(admin, accountNumber, 1);
        return rows.get(0);
    }

    private static BigDecimal balanceOf(String number) throws Exception {
        return tx.inTransaction(conn -> accountDAO.findByNumber(conn, number)).orElseThrow().getBalance();
    }

    private static User customer(String email) throws Exception {
        return new Customer(createCustomer(email), "Test User", email, "01700000000", null, FAKE_PIN_HASH, 0, false);
    }

    private static BigDecimal money(String value) {
        return new BigDecimal(value);
    }
}
