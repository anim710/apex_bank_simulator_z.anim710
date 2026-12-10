package com.bank.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.bank.dao.DatabaseTestSupport;
import com.bank.exception.AccountLockedException;
import com.bank.exception.InvalidPinException;
import com.bank.exception.PermissionDeniedException;
import com.bank.exception.ValidationException;
import com.bank.model.Customer;
import com.bank.model.Role;
import com.bank.model.User;

class AuthServiceTest extends DatabaseTestSupport {

    private static final String NID = "1234567890123";

    private AuthService auth;

    @BeforeEach
    void createService() {
        auth = new AuthService(tx, customerDAO);
    }

    @Test
    void registeredCustomerCanLogIn() throws Exception {
        User registered = auth.register("Rahim Uddin", "  Rahim@Example.com ", "01711-111111", "1990 1234 56", "1234");

        User loggedIn = auth.login("rahim@example.com", "1234");

        assertEquals(registered.getId(), loggedIn.getId());
        assertEquals(Role.CUSTOMER, loggedIn.getRole());
        assertEquals("01711111111", loggedIn.getPhone());
        assertEquals("1990123456", ((Customer) loggedIn).getNid());
    }

    @Test
    void pinIsStoredOnlyAsABcryptHash() throws Exception {
        User user = auth.register("Rahim", "rahim@example.com", "01711111111", NID, "1234");

        assertNotEquals("1234", user.getPinHash());
        assertTrue(user.getPinHash().startsWith("$2a$"));
    }

    @Test
    void duplicateEmailIsRejected() throws Exception {
        auth.register("Rahim", "rahim@example.com", "01711111111", NID, "1234");

        assertThrows(ValidationException.class,
                () -> auth.register("Other", "RAHIM@example.com", "01722222222", NID, "5678"));
    }

    @Test
    void badInputIsRejected() {
        assertThrows(ValidationException.class, () -> auth.register(" ", "a@b.com", "01711111111", NID, "1234"));
        assertThrows(ValidationException.class, () -> auth.register("A", "not-an-email", "01711111111", NID, "1234"));
        assertThrows(ValidationException.class, () -> auth.register("A", "a@b.com", "phone", NID, "1234"));
        assertThrows(ValidationException.class, () -> auth.register("A", "a@b.com", "01711111111", NID, "12"));
        assertThrows(ValidationException.class, () -> auth.register("A", "a@b.com", "01711111111", NID, "12ab"));
        assertThrows(ValidationException.class, () -> auth.register("A", "a@b.com", "01711111111", "12345", "1234"));
        assertThrows(ValidationException.class, () -> auth.register("A", "a@b.com", "01711111111", "12345678901", "1234"));
        assertThrows(ValidationException.class, () -> auth.register("A", "a@b.com", "01711111111", null, "1234"));
    }

    @Test
    void duplicateNidIsRejected() throws Exception {
        auth.register("Rahim", "rahim@example.com", "01711111111", NID, "1234");

        ValidationException error = assertThrows(ValidationException.class,
                () -> auth.register("Karim", "karim@example.com", "01722222222", NID, "5678"));
        assertEquals("This NID is already registered.", error.getMessage());
    }

    @Test
    void thirdWrongPinLocksTheLoginEvenForTheRightPin() throws Exception {
        auth.register("Rahim", "rahim@example.com", "01711111111", NID, "1234");

        assertThrows(InvalidPinException.class, () -> auth.login("rahim@example.com", "0000"));
        assertThrows(InvalidPinException.class, () -> auth.login("rahim@example.com", "0000"));
        assertThrows(AccountLockedException.class, () -> auth.login("rahim@example.com", "0000"));
        assertThrows(AccountLockedException.class, () -> auth.login("rahim@example.com", "1234"));
    }

    @Test
    void correctPinResetsTheWrongPinCounter() throws Exception {
        User user = auth.register("Rahim", "rahim@example.com", "01711111111", NID, "1234");
        assertThrows(InvalidPinException.class, () -> auth.login("rahim@example.com", "0000"));

        auth.login("rahim@example.com", "1234");

        User reloaded = tx.inTransaction(conn -> customerDAO.findById(conn, user.getId())).orElseThrow();
        assertEquals(0, reloaded.getFailedLoginAttempts());
    }

    @Test
    void unknownEmailGetsTheSameMessageAsAWrongPin() throws Exception {
        auth.register("Rahim", "rahim@example.com", "01711111111", NID, "1234");

        String unknownEmail = assertThrows(InvalidPinException.class,
                () -> auth.login("nobody@example.com", "1234")).getMessage();
        String wrongPin = assertThrows(InvalidPinException.class,
                () -> auth.login("rahim@example.com", "9999")).getMessage();

        assertEquals(wrongPin, unknownEmail);
    }

    @Test
    void changingPinNeedsTheCurrentPin() throws Exception {
        User user = auth.register("Rahim", "rahim@example.com", "01711111111", NID, "1234");

        assertThrows(InvalidPinException.class, () -> auth.changePin(user, "0000", "5678"));
        auth.changePin(user, "1234", "5678");

        assertEquals(user.getId(), auth.login("rahim@example.com", "5678").getId());
        assertThrows(InvalidPinException.class, () -> auth.login("rahim@example.com", "1234"));
    }

    @Test
    void wrongCurrentPinInChangePinCountsTowardsTheLock() throws Exception {
        User user = auth.register("Rahim", "rahim@example.com", "01711111111", NID, "1234");

        assertThrows(InvalidPinException.class, () -> auth.changePin(user, "0000", "5678"));
        assertThrows(InvalidPinException.class, () -> auth.changePin(user, "0000", "5678"));
        assertThrows(AccountLockedException.class, () -> auth.changePin(user, "0000", "5678"));
        assertThrows(AccountLockedException.class, () -> auth.login("rahim@example.com", "1234"));
    }

    @Test
    void lockedAdminFromAppPropertiesIsUnlockedOnStartup() throws Exception {
        auth.ensureAdminExists("admin@bank.local", "4321");
        for (int attempt = 0; attempt < AuthService.MAX_FAILED_ATTEMPTS; attempt++) {
            assertThrows(Exception.class, () -> auth.login("admin@bank.local", "0000"));
        }
        assertThrows(AccountLockedException.class, () -> auth.login("admin@bank.local", "4321"));

        auth.ensureAdminExists("admin@bank.local", "4321");

        assertEquals(Role.ADMIN, auth.login("admin@bank.local", "4321").getRole());
    }

    @Test
    void firstAdminIsCreatedOnlyOnce() throws Exception {
        boolean firstStart = auth.ensureAdminExists("admin@bank.local", "4321");
        boolean secondStart = auth.ensureAdminExists("admin@bank.local", "4321");

        assertTrue(firstStart);
        assertFalse(secondStart);
        assertEquals(Role.ADMIN, auth.login("admin@bank.local", "4321").getRole());
    }

    @Test
    void onlyAnAdminCanUnlockALogin() throws Exception {
        User customer = auth.register("Rahim", "rahim@example.com", "01711111111", NID, "1234");
        for (int attempt = 0; attempt < AuthService.MAX_FAILED_ATTEMPTS; attempt++) {
            assertThrows(Exception.class, () -> auth.login("rahim@example.com", "0000"));
        }
        auth.ensureAdminExists("admin@bank.local", "4321");
        User admin = auth.login("admin@bank.local", "4321");

        assertThrows(PermissionDeniedException.class, () -> auth.unlockUser(customer, customer.getId()));
        auth.unlockUser(admin, customer.getId());

        assertEquals(customer.getId(), auth.login("rahim@example.com", "1234").getId());
    }
}
