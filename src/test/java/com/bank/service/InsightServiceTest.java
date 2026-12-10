package com.bank.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.bank.ai.AiClient;
import com.bank.dao.DatabaseTestSupport;
import com.bank.exception.AiUnavailableException;
import com.bank.exception.PermissionDeniedException;
import com.bank.model.AccountType;
import com.bank.model.Admin;
import com.bank.model.Customer;
import com.bank.model.FraudFlag;
import com.bank.model.Loan;
import com.bank.model.Transaction;
import com.bank.model.TransactionType;
import com.bank.model.User;
import com.bank.observer.NotificationCenter;
import com.bank.util.TimeUtil;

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

    @Test
    void flagExplanationSendsReasonAndRecentActivityToAdminsOnly() throws Exception {
        FraudFlag flag = new FraudFlag(1, ALICE, "Large withdraw of 150000.00", TimeUtil.nowUtc());

        assertThrows(PermissionDeniedException.class, () -> insights.explainFlag(alice, flag));
        assertEquals("Fake answer", insights.explainFlag(admin(), flag));

        assertTrue(ai.prompt.contains("Large withdraw of 150000.00"), ai.prompt);
        assertTrue(ai.prompt.contains("| WITHDRAW | out | 700.00"), ai.prompt);
        assertTrue(ai.prompt.contains("| DEPOSIT | in | 2500.00"), ai.prompt);
        assertNoPersonalData(ai.prompt);
    }

    @Test
    void loanReviewSendsTheRequestAndHistoryToAdminsOnly() throws Exception {
        Loan loan = new LoanService(tx, loanDAO, accountDAO, transactionDAO)
                .apply(alice, ALICE, new BigDecimal("5000.00"), 12);

        assertThrows(PermissionDeniedException.class, () -> insights.reviewLoan(alice, loan));
        assertEquals("Fake answer", insights.reviewLoan(admin(), loan));

        assertTrue(ai.prompt.contains("Requested amount: 5000.00"), ai.prompt);
        assertTrue(ai.prompt.contains("Monthly installment (EMI): " + loan.emi().toPlainString()), ai.prompt);
        assertTrue(ai.prompt.contains("money in 2500.00, money out 1000.00, 3 transactions"), ai.prompt);
        assertTrue(ai.prompt.contains("Other loans of this customer:\n  (none)"), ai.prompt);
        assertTrue(ai.prompt.contains("Average money in per month: 833.33"), ai.prompt);
        assertTrue(ai.prompt.contains("Installment as a share of average monthly money in: 53%"), ai.prompt);
        assertTrue(ai.instructions.contains("Do not do your own arithmetic"));
        assertTrue(ai.instructions.contains("Suggestion: approve"));
        assertNoPersonalData(ai.prompt);
    }

    @Test
    void installmentShareSaysSoWhenNoMoneyCameIn() {
        assertEquals("Installment as a share of average monthly money in: no money came in\n",
                InsightService.installmentShare(new BigDecimal("444.24"), BigDecimal.ZERO));
    }

    @Test
    void onlyTheNewestRowsAreSent() {
        Transaction row = new Transaction(1, ALICE, TransactionType.DEPOSIT, BigDecimal.ONE, null, ALICE,
                BigDecimal.ONE, TimeUtil.nowUtc());
        String lines = InsightService.listRows(Collections.nCopies(InsightService.MAX_ROWS_SENT + 5, row));

        assertEquals(InsightService.MAX_ROWS_SENT, lines.lines().count());
        assertNoPersonalData(lines);
    }

    @Test
    void statementSummaryIsSkippedWhenAiIsOffOrFails() throws Exception {
        LocalDate today = LocalDate.now();
        assertEquals(Optional.of("Fake answer"), insights.statementSummary(alice, ALICE, today, today));
        assertTrue(ai.prompt.contains("Number of transactions: 3"), ai.prompt);
        assertNoPersonalData(ai.prompt);

        assertEquals(Optional.empty(), insights(null).statementSummary(alice, ALICE, today, today));
        AiClient failing = (instructions, prompt) -> {
            throw new AiUnavailableException("quota used up");
        };
        assertEquals(Optional.empty(), insights(failing).statementSummary(alice, ALICE, today, today));
        assertThrows(PermissionDeniedException.class, () -> insights.statementSummary(bob, ALICE, today, today));
    }

    private static User admin() {
        return new Admin(99, "Admin User", "admin@example.com", "01800000000", FAKE_PIN_HASH, 0, false);
    }

    private static void assertNoPersonalData(String prompt) {
        for (String secret : new String[] {ALICE, BOB, "alice@example.com", "bob@example.com", "Test User",
                "01700000000"}) {
            assertFalse(prompt.contains(secret), "Prompt leaks " + secret + ":\n" + prompt);
        }
    }

    private static InsightService insights(AiClient aiOrNull) {
        return new InsightService(tx, accountDAO, transactionDAO, loanDAO,
                new ReportService(tx, accountDAO, transactionDAO), aiOrNull);
    }

    private static User customer(String email) throws Exception {
        return new Customer(createCustomer(email), "Test User", email, "01700000000", null, FAKE_PIN_HASH, 0, false);
    }
}
