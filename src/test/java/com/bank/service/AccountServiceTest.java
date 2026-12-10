package com.bank.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.bank.dao.DatabaseTestSupport;
import com.bank.exception.AccountFrozenException;
import com.bank.exception.PermissionDeniedException;
import com.bank.exception.ValidationException;
import com.bank.model.Account;
import com.bank.model.AccountStatus;
import com.bank.model.AccountType;
import com.bank.model.Admin;
import com.bank.model.Customer;
import com.bank.model.Transaction;
import com.bank.model.TransactionType;
import com.bank.model.User;
import com.bank.observer.NotificationCenter;

class AccountServiceTest extends DatabaseTestSupport {

    private AccountService accounts;
    private TransactionService transactions;
    private User alice;
    private User bob;
    private User admin;

    @BeforeEach
    void setUp() throws Exception {
        accounts = new AccountService(tx, accountDAO, transactionDAO);
        transactions = transactionService(new NotificationCenter());
        alice = customer("alice@example.com");
        bob = customer("bob@example.com");
        Admin newAdmin = new Admin(0, "Admin", "admin@example.com", "0000000", FAKE_PIN_HASH, 0, false);
        long adminId = tx.inTransaction(conn -> customerDAO.save(conn, newAdmin));
        admin = new Admin(adminId, "Admin", "admin@example.com", "0000000", FAKE_PIN_HASH, 0, false);
    }

    @Test
    void openingAnAccountRecordsTheFirstDeposit() throws Exception {
        Account account = accounts.openAccount(alice, AccountType.SAVINGS, money("1000.00"));

        assertTrue(account.getAccountNumber().matches("[1-9][0-9]{9}"));
        assertEquals(money("1000.00"), account.getBalance());
        List<Transaction> history = transactions.recentTransactions(alice, account.getAccountNumber(), 10);
        assertEquals(1, history.size());
        assertEquals(TransactionType.DEPOSIT, history.get(0).type());
    }

    @Test
    void currentAccountMayStartEmptyButFixedDepositMayNot() throws Exception {
        Account current = accounts.openAccount(alice, AccountType.CURRENT, BigDecimal.ZERO);

        assertEquals(0, transactions.recentTransactions(alice, current.getAccountNumber(), 10).size());
        assertThrows(ValidationException.class,
                () -> accounts.openAccount(alice, AccountType.FIXED_DEPOSIT, BigDecimal.ZERO));
    }

    @Test
    void adminsCannotOpenAccounts() {
        assertThrows(PermissionDeniedException.class,
                () -> accounts.openAccount(admin, AccountType.SAVINGS, money("10.00")));
    }

    @Test
    void customersSeeOnlyTheirOwnAccounts() throws Exception {
        accounts.openAccount(alice, AccountType.SAVINGS, money("10.00"));
        accounts.openAccount(alice, AccountType.CURRENT, BigDecimal.ZERO);
        accounts.openAccount(bob, AccountType.SAVINGS, money("10.00"));

        assertEquals(2, accounts.myAccounts(alice).size());
        assertEquals(1, accounts.myAccounts(bob).size());
    }

    @Test
    void onlyTheOwnerCanCloseAndOnlyWhenEmpty() throws Exception {
        Account withMoney = accounts.openAccount(alice, AccountType.SAVINGS, money("10.00"));
        Account empty = accounts.openAccount(alice, AccountType.CURRENT, BigDecimal.ZERO);

        assertThrows(PermissionDeniedException.class, () -> accounts.closeAccount(bob, empty.getAccountNumber()));
        assertThrows(ValidationException.class, () -> accounts.closeAccount(alice, withMoney.getAccountNumber()));
        accounts.closeAccount(alice, empty.getAccountNumber());

        Account closed = accounts.myAccounts(alice).stream()
                .filter(a -> a.getAccountNumber().equals(empty.getAccountNumber())).findFirst().orElseThrow();
        assertEquals(AccountStatus.CLOSED, closed.getStatus());
    }

    @Test
    void onlyAnAdminCanFreezeAndAFrozenAccountRefusesMoney() throws Exception {
        String number = accounts.openAccount(alice, AccountType.SAVINGS, money("10.00")).getAccountNumber();

        assertThrows(PermissionDeniedException.class, () -> accounts.freeze(alice, number));
        accounts.freeze(admin, number);
        assertThrows(AccountFrozenException.class, () -> transactions.deposit(alice, number, money("5.00")));

        accounts.unfreeze(admin, number);
        assertEquals(money("15.00"), transactions.deposit(alice, number, money("5.00")).getBalance());
    }

    @Test
    void totalDepositsIsForAdminsOnly() throws Exception {
        accounts.openAccount(alice, AccountType.SAVINGS, money("100.00"));
        accounts.openAccount(bob, AccountType.FIXED_DEPOSIT, money("250.00"));

        assertEquals(money("350.00"), accounts.totalDeposits(admin));
        assertThrows(PermissionDeniedException.class, () -> accounts.totalDeposits(alice));
    }

    private static User customer(String email) throws Exception {
        long id = createCustomer(email);
        return new Customer(id, "Test User", email, "01700000000", null, FAKE_PIN_HASH, 0, false);
    }

    private static BigDecimal money(String value) {
        return new BigDecimal(value);
    }
}
