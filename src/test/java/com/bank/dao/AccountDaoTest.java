package com.bank.dao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.bank.model.Account;
import com.bank.model.AccountStatus;
import com.bank.model.AccountType;
import com.bank.model.CurrentAccount;
import com.bank.model.FixedDepositAccount;
import com.bank.model.SavingsAccount;
import com.bank.util.AccountFactory;

class AccountDaoTest extends DatabaseTestSupport {

    @Test
    void eachAccountTypeIsLoadedWithItsOwnTerms() throws Exception {
        long owner = createCustomer("owner@example.com");
        createAccount(AccountType.SAVINGS, owner, "1000000001", "1500.00");
        createAccount(AccountType.CURRENT, owner, "1000000002", "0.00");
        Account fixed = createAccount(AccountType.FIXED_DEPOSIT, owner, "1000000003", "20000.00");

        SavingsAccount savings = (SavingsAccount) load("1000000001");
        assertEquals(new BigDecimal("1500.00"), savings.getBalance());
        assertEquals(0, AccountFactory.SAVINGS_INTEREST_RATE.compareTo(savings.getInterestRate()));
        assertEquals(0, AccountFactory.SAVINGS_DAILY_WITHDRAW_LIMIT.compareTo(savings.getDailyWithdrawLimit()));

        CurrentAccount current = (CurrentAccount) load("1000000002");
        assertEquals(0, AccountFactory.CURRENT_OVERDRAFT_LIMIT.compareTo(current.getOverdraftLimit()));

        FixedDepositAccount loadedFixed = (FixedDepositAccount) load("1000000003");
        assertEquals(((FixedDepositAccount) fixed).getMaturityDate(), loadedFixed.getMaturityDate());
        assertEquals(AccountStatus.ACTIVE, loadedFixed.getStatus());
    }

    @Test
    void balanceAndStatusUpdatesAreSaved() throws Exception {
        long owner = createCustomer("owner@example.com");
        createAccount(AccountType.SAVINGS, owner, "1000000001", "100.00");

        tx.inTransaction(conn -> {
            accountDAO.updateBalance(conn, "1000000001", new BigDecimal("75.25"));
            accountDAO.updateStatus(conn, "1000000001", AccountStatus.FROZEN);
            return null;
        });

        Account account = load("1000000001");
        assertEquals(new BigDecimal("75.25"), account.getBalance());
        assertEquals(AccountStatus.FROZEN, account.getStatus());
    }

    @Test
    void findByCustomerReturnsOnlyTheirAccounts() throws Exception {
        long alice = createCustomer("alice@example.com");
        long bob = createCustomer("bob@example.com");
        createAccount(AccountType.SAVINGS, alice, "1000000001", "10.00");
        createAccount(AccountType.CURRENT, alice, "1000000002", "10.00");
        createAccount(AccountType.SAVINGS, bob, "1000000003", "10.00");

        List<Account> aliceAccounts = tx.inTransaction(conn -> accountDAO.findByCustomer(conn, alice));

        assertEquals(2, aliceAccounts.size());
        assertTrue(aliceAccounts.stream().allMatch(a -> a.getCustomerId() == alice));
        assertInstanceOf(SavingsAccount.class, aliceAccounts.get(0));
    }

    @Test
    void totalDepositsSkipsClosedAccountsAndOverdrafts() throws Exception {
        long owner = createCustomer("owner@example.com");
        createAccount(AccountType.SAVINGS, owner, "1000000001", "1000.00");
        createAccount(AccountType.SAVINGS, owner, "1000000002", "500.00");
        createAccount(AccountType.CURRENT, owner, "1000000003", "-200.00");
        tx.inTransaction(conn -> {
            accountDAO.updateStatus(conn, "1000000002", AccountStatus.CLOSED);
            return null;
        });

        assertEquals(new BigDecimal("1000.00"), tx.inTransaction(accountDAO::totalDeposits));
    }

    private static Account load(String number) throws Exception {
        return tx.inTransaction(conn -> accountDAO.findByNumber(conn, number)).orElseThrow();
    }
}
