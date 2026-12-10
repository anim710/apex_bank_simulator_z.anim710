package com.bank.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.bank.ai.AiClient;
import com.bank.dao.DatabaseTestSupport;
import com.bank.exception.AiUnavailableException;
import com.bank.exception.PermissionDeniedException;
import com.bank.model.AccountType;
import com.bank.model.Customer;
import com.bank.model.User;
import com.bank.observer.NotificationCenter;

class InsightServiceTest extends DatabaseTestSupport {

    private static final String ALICE = "1000000001";
    private static final String BOB = "2000000001";

    /** Remembers what it was asked and answers with a fixed text. */
    private static final class FakeAi implements AiClient {
        String instructions;
        String prompt;

        @Override
        public String generate(String instructions, String prompt) {
            this.instructions = instructions;
            this.prompt = prompt;
            return "Fake answer";
        }
    }

    private FakeAi ai;
    private InsightService insights;
    private User alice;
    private User bob;

    @BeforeEach
    void setUp() throws Exception {
        ai = new FakeAi();
        insights = insights(ai);
        alice = customer("alice@example.com");
        bob = customer("bob@example.com");
        createAccount(AccountType.SAVINGS, alice.getId(), ALICE, "1000.00");
        createAccount(AccountType.CURRENT, bob.getId(), BOB, "0.00");

        TransactionService transactions = transactionService(new NotificationCenter());
        transactions.deposit(alice, ALICE, new BigDecimal("2500.00"));
        transactions.withdraw(alice, ALICE, new BigDecimal("700.00"));
        transactions.transfer(alice, ALICE, BOB, new BigDecimal("300.00"));
    }

    @Test
    void monthExplanationSendsTotalsButNoIdentityOrAccountNumbers() throws Exception {
        assertEquals("Fake answer", insights.explainMonth(alice, ALICE));

        assertTrue(ai.prompt.contains("deposited 2500.00"), ai.prompt);
        assertTrue(ai.prompt.contains("withdrawn 700.00"), ai.prompt);
        assertTrue(ai.prompt.contains("transfers out 300.00"), ai.prompt);
        assertTrue(ai.prompt.contains("SAVINGS"), ai.prompt);
        assertTrue(ai.instructions.contains("plain text"));
        assertNoPersonalData(ai.prompt);
    }

    @Test
    void customersCannotAskAboutSomeoneElsesAccount() {
        assertThrows(PermissionDeniedException.class, () -> insights.explainMonth(bob, ALICE));
    }

    @Test
    void switchedOffAiGivesAClearMessage() {
        InsightService off = insights(null);

        assertFalse(off.isEnabled());
        AiUnavailableException problem =
                assertThrows(AiUnavailableException.class, () -> off.explainMonth(alice, ALICE));
        assertTrue(problem.getMessage().contains("ai.api.key"));
    }

    private static void assertNoPersonalData(String prompt) {
        for (String secret : new String[] {ALICE, BOB, "alice@example.com", "bob@example.com", "Test User",
                "01700000000"}) {
            assertFalse(prompt.contains(secret), "Prompt leaks " + secret + ":\n" + prompt);
        }
    }

    private static InsightService insights(AiClient aiOrNull) {
        return new InsightService(tx, accountDAO, new ReportService(tx, accountDAO, transactionDAO), aiOrNull);
    }

    private static User customer(String email) throws Exception {
        return new Customer(createCustomer(email), "Test User", email, "01700000000", null, FAKE_PIN_HASH, 0, false);
    }
}
