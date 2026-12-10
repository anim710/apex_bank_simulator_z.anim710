package com.bank.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.bank.dao.DatabaseTestSupport;
import com.bank.exception.PermissionDeniedException;
import com.bank.exception.ValidationException;
import com.bank.model.AccountType;
import com.bank.model.Admin;
import com.bank.model.Customer;
import com.bank.model.Loan;
import com.bank.model.LoanStatus;
import com.bank.model.User;

class LoanServiceTest extends DatabaseTestSupport {

    private static final String ALICE_SAVINGS = "1000000001";
    private static final String ALICE_FIXED = "1000000002";

    private LoanService loans;
    private User alice;
    private User bob;
    private User admin;

    @BeforeEach
    void setUp() throws Exception {
        loans = new LoanService(tx, loanDAO, accountDAO, transactionDAO);
        alice = customer("alice@example.com");
        bob = customer("bob@example.com");
        long adminId = tx.inTransaction(conn -> customerDAO.save(conn,
                new Admin(0, "Admin", "admin@example.com", "0000000", FAKE_PIN_HASH, 0, false)));
        admin = new Admin(adminId, "Admin", "admin@example.com", "0000000", FAKE_PIN_HASH, 0, false);
        createAccount(AccountType.SAVINGS, alice.getId(), ALICE_SAVINGS, "0.00");
        createAccount(AccountType.FIXED_DEPOSIT, alice.getId(), ALICE_FIXED, "5000.00");
    }

    @Test
    void reminderOnlyWhenAnInstallmentIsDueSoonOrOverdue() {
        Loan loan = new Loan(7, 1, "1000000001", new BigDecimal("3000.00"), LoanService.YEARLY_RATE, 3,
                new BigDecimal("1020.07"), 0, LoanStatus.APPROVED, LocalDateTime.of(2026, 1, 10, 9, 0));
        // First installment is due one month after the request: 2026-02-10.

        assertTrue(LoanService.reminderFor(loan, LocalDate.of(2026, 2, 6)).isEmpty());
        assertEquals("Loan #7: installment of 1020.07 is due on 2026-02-10.",
                LoanService.reminderFor(loan, LocalDate.of(2026, 2, 7)).orElseThrow());
        assertEquals("Loan #7: installment of 1020.07 is OVERDUE since 2026-02-10.",
                LoanService.reminderFor(loan, LocalDate.of(2026, 2, 11)).orElseThrow());

        Loan pending = new Loan(8, 1, "1000000001", new BigDecimal("3000.00"), LoanService.YEARLY_RATE, 3,
                new BigDecimal("1020.07"), 0, LoanStatus.PENDING, LocalDateTime.of(2026, 1, 10, 9, 0));
        assertTrue(LoanService.reminderFor(pending, LocalDate.of(2026, 3, 1)).isEmpty());
    }

    @Test
    void emiMatchesTheStandardFormula() {
        assertEquals(money("1066.19"), LoanService.calculateEmi(money("12000"), new BigDecimal("0.12"), 12));
        assertEquals(money("2224.44"), LoanService.calculateEmi(money("100000"), new BigDecimal("0.12"), 60));
        assertEquals(money("100.00"), LoanService.calculateEmi(money("1200"), BigDecimal.ZERO, 12));
    }

    @Test
    void applicationsAreChecked() {
        assertThrows(ValidationException.class, () -> loans.apply(alice, ALICE_SAVINGS, money("999.99"), 12));
        assertThrows(ValidationException.class, () -> loans.apply(alice, ALICE_SAVINGS, money("5000"), 2));
        assertThrows(ValidationException.class, () -> loans.apply(alice, ALICE_FIXED, money("5000"), 12));
        assertThrows(PermissionDeniedException.class, () -> loans.apply(bob, ALICE_SAVINGS, money("5000"), 12));
    }

    @Test
    void approvingPaysTheLoanIntoTheAccountOnce() throws Exception {
        Loan loan = loans.apply(alice, ALICE_SAVINGS, money("12000.00"), 12);
        assertEquals(LoanStatus.PENDING, loan.status());
        assertEquals(1, loans.pendingLoans(admin).size());

        assertThrows(PermissionDeniedException.class, () -> loans.approve(alice, loan.id()));
        loans.approve(admin, loan.id());

        assertEquals(money("12000.00"), balanceOf(ALICE_SAVINGS));
        assertEquals(LoanStatus.APPROVED, loans.myLoans(alice).get(0).status());
        assertThrows(ValidationException.class, () -> loans.approve(admin, loan.id()));
        assertEquals(money("12000.00"), balanceOf(ALICE_SAVINGS));
    }

    @Test
    void aRejectedLoanPaysNothingAndCannotBeRepaid() throws Exception {
        Loan loan = loans.apply(alice, ALICE_SAVINGS, money("5000.00"), 6);

        loans.reject(admin, loan.id());

        assertEquals(money("0.00"), balanceOf(ALICE_SAVINGS));
        assertThrows(ValidationException.class, () -> loans.payInstallment(alice, loan.id()));
    }

    @Test
    void payingEveryInstallmentClosesTheLoan() throws Exception {
        Loan loan = loans.apply(alice, ALICE_SAVINGS, money("3000.00"), 3);
        loans.approve(admin, loan.id());
        // Installments include interest, so the customer needs a little of their own money too.
        tx.inTransaction(conn -> {
            accountDAO.updateBalance(conn, ALICE_SAVINGS, money("3100.00"));
            return null;
        });

        assertThrows(PermissionDeniedException.class, () -> loans.payInstallment(bob, loan.id()));
        loans.payInstallment(alice, loan.id());
        loans.payInstallment(alice, loan.id());
        Loan last = loans.payInstallment(alice, loan.id());

        assertEquals(LoanStatus.CLOSED, last.status());
        assertEquals(0, last.remainingInstallments());
        BigDecimal paidBack = loan.emi().multiply(BigDecimal.valueOf(3));
        assertEquals(money("3100.00").subtract(paidBack), balanceOf(ALICE_SAVINGS));
        assertThrows(ValidationException.class, () -> loans.payInstallment(alice, loan.id()));
    }

    private static BigDecimal balanceOf(String number) throws Exception {
        return tx.inTransaction(conn -> accountDAO.findByNumber(conn, number)).orElseThrow().getBalance();
    }

    private static User customer(String email) throws Exception {
        return new Customer(createCustomer(email), "Test User", email, "01700000000", null, FAKE_PIN_HASH, 0, false);
    }

    private static BigDecimal money(String value) {
        return new BigDecimal(value).setScale(2);
    }
}
