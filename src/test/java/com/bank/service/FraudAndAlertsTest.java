package com.bank.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.bank.dao.DatabaseTestSupport;
import com.bank.exception.PermissionDeniedException;
import com.bank.model.AccountType;
import com.bank.model.Customer;
import com.bank.model.FraudFlag;
import com.bank.model.User;
import com.bank.observer.LargeWithdrawalAlert;
import com.bank.observer.LowBalanceAlert;
import com.bank.observer.NotificationCenter;

/** Fraud flags and Observer alerts, triggered by real withdrawals. */
class FraudAndAlertsTest extends DatabaseTestSupport {

    private static final String ACCOUNT = "1000000001";

    private NotificationCenter notifications;
    private TransactionService transactions;
    private FraudDetectionService fraud;
    private User alice;

    @BeforeEach
    void setUp() throws Exception {
        notifications = new NotificationCenter();
        notifications.subscribe(new LowBalanceAlert(new BigDecimal("1000.00"), notifications::addAlert));
        notifications.subscribe(new LargeWithdrawalAlert(new BigDecimal("50000.00"), notifications::addAlert));
        transactions = transactionService(notifications);
        fraud = new FraudDetectionService(tx, fraudFlagDAO, transactionDAO);
        long id = createCustomer("alice@example.com");
        alice = new Customer(id, "Alice", "alice@example.com", "01700000000", null, FAKE_PIN_HASH, 0, false);
    }

    @Test
    void aVeryLargeWithdrawalIsFlaggedAndAlerted() throws Exception {
        createAccount(AccountType.CURRENT, alice.getId(), ACCOUNT, "200000.00");

        transactions.withdraw(alice, ACCOUNT, new BigDecimal("150000.00"));

        List<FraudFlag> flags = tx.inTransaction(conn -> fraudFlagDAO.findRecent(conn, 10));
        assertEquals(1, flags.size());
        assertTrue(flags.get(0).reason().startsWith("Large withdraw"), flags.get(0).reason());
        assertTrue(notifications.alertsFor(alice.getId()).stream().anyMatch(alert -> alert.startsWith("Large withdrawal")));
    }

    @Test
    void theSixthWithdrawalWithinAMinuteIsFlagged() throws Exception {
        createAccount(AccountType.CURRENT, alice.getId(), ACCOUNT, "10000.00");

        for (int i = 0; i < FraudDetectionService.MAX_WITHDRAWALS_PER_MINUTE; i++) {
            transactions.withdraw(alice, ACCOUNT, new BigDecimal("10.00"));
        }
        assertTrue(tx.inTransaction(conn -> fraudFlagDAO.findRecent(conn, 10)).isEmpty());

        transactions.withdraw(alice, ACCOUNT, new BigDecimal("10.00"));

        List<FraudFlag> flags = tx.inTransaction(conn -> fraudFlagDAO.findRecent(conn, 10));
        assertEquals(1, flags.size());
        assertEquals("6 withdrawals within one minute", flags.get(0).reason());
    }

    @Test
    void lowBalanceAlertOnlyWhenMoneyLeaves() throws Exception {
        createAccount(AccountType.SAVINGS, alice.getId(), ACCOUNT, "1500.00");

        transactions.deposit(alice, ACCOUNT, new BigDecimal("1.00"));
        assertTrue(notifications.alertsFor(alice.getId()).isEmpty());

        transactions.withdraw(alice, ACCOUNT, new BigDecimal("600.00"));
        List<String> alerts = notifications.alertsFor(alice.getId());
        assertEquals(1, alerts.size());
        assertTrue(alerts.get(0).startsWith("Low balance"), alerts.get(0));
    }

    @Test
    void alertsGoOnlyToTheAccountOwner() throws Exception {
        long bobId = createCustomer("bob@example.com");
        createAccount(AccountType.SAVINGS, alice.getId(), ACCOUNT, "1500.00");

        transactions.withdraw(alice, ACCOUNT, new BigDecimal("600.00"));

        assertTrue(notifications.alertsFor(bobId).isEmpty());
        assertEquals(1, notifications.alertsFor(alice.getId()).size());
    }

    @Test
    void alertsStayUntilLogoutAndOnlyTheNewestAreKept() throws Exception {
        createAccount(AccountType.CURRENT, alice.getId(), ACCOUNT, "100000.00");
        transactions.withdraw(alice, ACCOUNT, new BigDecimal("60000.00"));

        assertEquals(1, notifications.alertsFor(alice.getId()).size());
        assertEquals(1, notifications.alertsFor(alice.getId()).size(), "reading must not remove alerts");

        for (int i = 0; i < NotificationCenter.MAX_ALERTS_KEPT + 5; i++) {
            notifications.addAlert(alice.getId(), "alert " + i);
        }
        List<String> kept = notifications.alertsFor(alice.getId());
        assertEquals(NotificationCenter.MAX_ALERTS_KEPT, kept.size());
        assertEquals("alert " + (NotificationCenter.MAX_ALERTS_KEPT + 4), kept.get(kept.size() - 1));

        notifications.clearAlerts(alice.getId());
        assertTrue(notifications.alertsFor(alice.getId()).isEmpty());
    }

    @Test
    void onlyAnAdminCanSeeFraudFlags() {
        assertThrows(PermissionDeniedException.class, () -> fraud.recentFlags(alice, 10));
    }
}
