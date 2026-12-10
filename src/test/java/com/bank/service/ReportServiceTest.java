package com.bank.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.Collections;
import java.util.List;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.bank.dao.DatabaseTestSupport;
import com.bank.exception.PermissionDeniedException;
import com.bank.exception.ValidationException;
import com.bank.model.AccountType;
import com.bank.model.Customer;
import com.bank.model.Transaction;
import com.bank.model.TransactionType;
import com.bank.model.User;
import com.bank.observer.NotificationCenter;

class ReportServiceTest extends DatabaseTestSupport {

    private static final String ALICE = "1000000001";
    private static final String BOB = "2000000001";
    private static final LocalDate TODAY = LocalDate.now();

    private ReportService reports;
    private User alice;
    private User bob;

    @BeforeEach
    void setUp() throws Exception {
        reports = new ReportService(tx, accountDAO, transactionDAO);
        alice = customer("alice@example.com");
        bob = customer("bob@example.com");
        createAccount(AccountType.CURRENT, alice.getId(), ALICE, "0.00");
        createAccount(AccountType.CURRENT, bob.getId(), BOB, "0.00");

        TransactionService transactions = transactionService(new NotificationCenter());
        transactions.deposit(alice, ALICE, money("100.00"));
        transactions.withdraw(alice, ALICE, money("30.00"));
        transactions.transfer(alice, ALICE, BOB, money("20.00"));
    }

    @Test
    void historyFiltersByDateAndType() throws Exception {
        assertEquals(3, reports.history(alice, ALICE, TODAY, TODAY, null).size());
        assertEquals(1, reports.history(alice, ALICE, TODAY, TODAY, TransactionType.DEPOSIT).size());
        assertTrue(reports.history(alice, ALICE, TODAY.minusDays(7), TODAY.minusDays(1), null).isEmpty());
    }

    @Test
    void historyChecksDatesAndOwner() {
        assertThrows(ValidationException.class, () -> reports.history(alice, ALICE, TODAY, TODAY.minusDays(1), null));
        assertThrows(PermissionDeniedException.class, () -> reports.history(bob, ALICE, TODAY, TODAY, null));
    }

    @Test
    void monthlySummaryAddsUpEachKindOfMovement() throws Exception {
        ReportService.MonthlySummary aliceMonth = reports.monthlySummary(alice, ALICE, YearMonth.now());
        ReportService.MonthlySummary bobMonth = reports.monthlySummary(bob, BOB, YearMonth.now());

        assertEquals(money("100.00"), aliceMonth.deposited());
        assertEquals(money("30.00"), aliceMonth.withdrawn());
        assertEquals(money("20.00"), aliceMonth.transferredOut());
        assertEquals(BigDecimal.ZERO, aliceMonth.transferredIn());
        assertEquals(money("20.00"), bobMonth.transferredIn());
    }

    @Test
    void csvExportHasAHeaderAndOneLinePerTransaction(@TempDir Path folder) throws Exception {
        Path file = folder.resolve("statement.csv");

        reports.exportCsv(alice, ALICE, TODAY, TODAY, file);

        List<String> lines = Files.readAllLines(file);
        assertEquals("Date,Type,Amount,From,To,Balance after", lines.get(0));
        assertEquals(4, lines.size());
        assertTrue(lines.get(1).contains(",DEPOSIT,+100.00,," + ALICE + ",100.00"), lines.get(1));
        assertTrue(lines.get(3).contains(",TRANSFER,-20.00," + ALICE + "," + BOB + ",50.00"), lines.get(3));
    }

    @Test
    void pdfExportContainsEveryTransaction(@TempDir Path folder) throws Exception {
        Path file = folder.resolve("statement.pdf");

        reports.exportPdf(alice, ALICE, TODAY, TODAY, null, file);

        try (PDDocument pdf = Loader.loadPDF(file.toFile())) {
            String text = new PDFTextStripper().getText(pdf);
            assertTrue(text.contains("Account " + ALICE), text);
            assertTrue(text.contains("+100.00"), text);
            assertTrue(text.contains("-30.00"), text);
            assertTrue(text.contains("-20.00"), text);
        }
    }

    @Test
    void pdfShowsTheSummaryEvenWithCharactersTheFontCannotDraw(@TempDir Path folder) throws Exception {
        Path file = folder.resolve("summary.pdf");
        String summary = "You “saved” money – nice ✅. " + "More words to wrap. ".repeat(20);

        reports.exportPdf(alice, ALICE, TODAY, TODAY, summary, file);

        try (PDDocument pdf = Loader.loadPDF(file.toFile())) {
            String text = new PDFTextStripper().getText(pdf);
            assertTrue(text.contains("Summary (written by AI)"), text);
            assertTrue(text.contains("You \"saved\" money - nice ."), text);
            assertTrue(text.contains("+100.00"), text);
        }
    }

    @Test
    void longPdfStatementsContinueOnNewPages(@TempDir Path folder) throws Exception {
        Transaction row = new Transaction(1, ALICE, TransactionType.DEPOSIT, money("1.00"), null, ALICE,
                money("1.00"), LocalDateTime.of(2026, 1, 1, 10, 0));
        Path file = folder.resolve("long.pdf");

        StatementPdf.write(ALICE, TODAY, TODAY, null, Collections.nCopies(120, row), file);

        try (PDDocument pdf = Loader.loadPDF(file.toFile())) {
            assertTrue(pdf.getNumberOfPages() >= 3, "pages: " + pdf.getNumberOfPages());
            String text = new PDFTextStripper().getText(pdf);
            assertEquals(120, text.split("\\+1\\.00", -1).length - 1);
        }
    }

    @Test
    void recentActivityAddsMoneyInAndOutPerMonth() throws Exception {
        List<ReportService.MonthActivity> activity = reports.recentActivity(alice, 6);

        assertEquals(6, activity.size());
        ReportService.MonthActivity thisMonth = activity.get(5);
        assertEquals(YearMonth.now(), thisMonth.month());
        assertEquals(money("100.00"), thisMonth.moneyIn());
        assertEquals(money("50.00"), thisMonth.moneyOut());
        assertEquals(BigDecimal.ZERO, activity.get(0).moneyIn());
    }

    @Test
    void activityIgnoresRowsOutsideTheMonths() {
        YearMonth first = YearMonth.of(2026, 1);
        Transaction inRange = new Transaction(1, ALICE, TransactionType.DEPOSIT, money("5.00"), null, ALICE,
                money("5.00"), LocalDateTime.of(2026, 2, 15, 12, 0));
        Transaction tooOld = new Transaction(2, ALICE, TransactionType.DEPOSIT, money("7.00"), null, ALICE,
                money("12.00"), LocalDateTime.of(2025, 6, 15, 12, 0));

        List<ReportService.MonthActivity> activity = ReportService.activityByMonth(List.of(inRange, tooOld), first, 3);

        assertEquals(List.of(YearMonth.of(2026, 1), YearMonth.of(2026, 2), YearMonth.of(2026, 3)),
                activity.stream().map(ReportService.MonthActivity::month).toList());
        assertEquals(money("5.00"), activity.get(1).moneyIn());
    }

    private static User customer(String email) throws Exception {
        return new Customer(createCustomer(email), "Test User", email, "01700000000", null, FAKE_PIN_HASH, 0, false);
    }

    private static BigDecimal money(String value) {
        return new BigDecimal(value);
    }
}
