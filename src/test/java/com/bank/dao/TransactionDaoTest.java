package com.bank.dao;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.bank.model.AccountType;
import com.bank.model.Transaction;
import com.bank.model.TransactionType;

class TransactionDaoTest extends DatabaseTestSupport {

    private static final String MINE = "1000000001";
    private static final String OTHER = "1000000002";
    private static final LocalDateTime NOON = LocalDateTime.of(2026, 12, 1, 12, 0);

    @BeforeEach
    void createAccounts() throws Exception {
        long owner = createCustomer("owner@example.com");
        createAccount(AccountType.SAVINGS, owner, MINE, "0.00");
        createAccount(AccountType.SAVINGS, owner, OTHER, "0.00");
    }

    @Test
    void recentTransactionsAreNewestFirstAndLimited() throws Exception {
        save(TransactionType.DEPOSIT, "100.00", null, MINE, NOON);
        save(TransactionType.DEPOSIT, "200.00", null, MINE, NOON.plusMinutes(1));
        save(TransactionType.DEPOSIT, "300.00", null, MINE, NOON.plusMinutes(2));

        List<Transaction> recent = tx.inTransaction(conn -> transactionDAO.findRecent(conn, MINE, 2));

        assertEquals(2, recent.size());
        assertEquals(new BigDecimal("300.00"), recent.get(0).amount());
        assertEquals(new BigDecimal("200.00"), recent.get(1).amount());
    }

    @Test
    void outgoingSumCountsWithdrawalsAndOutgoingTransfersSinceTheGivenTime() throws Exception {
        save(TransactionType.WITHDRAW, "50.00", MINE, null, NOON.minusHours(1));  // too early
        save(TransactionType.WITHDRAW, "100.00", MINE, null, NOON);
        save(TransactionType.TRANSFER, "25.00", MINE, OTHER, NOON.plusMinutes(5));
        save(TransactionType.DEPOSIT, "999.00", null, MINE, NOON.plusMinutes(6));  // money in, not out
        save(TransactionType.FEE, "10.00", MINE, null, NOON.plusMinutes(7));       // fee, not a withdrawal

        BigDecimal outgoing = tx.inTransaction(conn -> transactionDAO.sumOutgoingSince(conn, MINE, NOON));
        int withdrawals = tx.inTransaction(conn -> transactionDAO.countWithdrawalsSince(conn, MINE, NOON));

        assertEquals(new BigDecimal("125.00"), outgoing);
        assertEquals(1, withdrawals);
    }

    @Test
    void searchFiltersByTimeWindowAndType() throws Exception {
        save(TransactionType.DEPOSIT, "1.00", null, MINE, NOON.minusDays(1));
        save(TransactionType.DEPOSIT, "2.00", null, MINE, NOON);
        save(TransactionType.WITHDRAW, "3.00", MINE, null, NOON.plusHours(1));
        save(TransactionType.DEPOSIT, "4.00", null, MINE, NOON.plusDays(1));

        List<Transaction> all = tx.inTransaction(conn ->
                transactionDAO.search(conn, MINE, NOON, NOON.plusDays(1), null));
        List<Transaction> depositsOnly = tx.inTransaction(conn ->
                transactionDAO.search(conn, MINE, NOON, NOON.plusDays(1), TransactionType.DEPOSIT));

        assertEquals(2, all.size());
        assertEquals(new BigDecimal("2.00"), all.get(0).amount());
        assertEquals(1, depositsOnly.size());
    }

    private static void save(TransactionType type, String amount, String from, String to, LocalDateTime at)
            throws Exception {
        Transaction transaction = new Transaction(0, MINE, type, new BigDecimal(amount), from, to,
                BigDecimal.ZERO, at);
        tx.inTransaction(conn -> {
            transactionDAO.save(conn, transaction);
            return null;
        });
    }
}
