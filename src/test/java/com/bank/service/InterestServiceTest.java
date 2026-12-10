package com.bank.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.YearMonth;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.bank.dao.DatabaseTestSupport;
import com.bank.exception.PermissionDeniedException;
import com.bank.exception.ValidationException;
import com.bank.model.AccountStatus;
import com.bank.model.AccountType;
import com.bank.model.Admin;
import com.bank.model.Customer;
import com.bank.model.User;

class InterestServiceTest extends DatabaseTestSupport {

    private static final YearMonth DECEMBER = YearMonth.of(2026, 12);

    private InterestService interest;
    private User customer;
    private User admin;

    @BeforeEach
    void setUp() throws Exception {
        interest = new InterestService(tx, accountDAO, transactionDAO, interestRunDAO);
        long customerId = createCustomer("alice@example.com");
        customer = new Customer(customerId, "Alice", "alice@example.com", "01700000000", null, FAKE_PIN_HASH, 0, false);
        long adminId = tx.inTransaction(conn -> customerDAO.save(conn,
                new Admin(0, "Admin", "admin@example.com", "0000000", FAKE_PIN_HASH, 0, false)));
        admin = new Admin(adminId, "Admin", "admin@example.com", "0000000", FAKE_PIN_HASH, 0, false);
    }

    @Test
    void paysInterestAndChargesMonthlyFees() throws Exception {
        createAccount(AccountType.SAVINGS, customer.getId(), "1000000001", "12000.00");
        createAccount(AccountType.SAVINGS, customer.getId(), "1000000002", "400.00");
        createAccount(AccountType.CURRENT, customer.getId(), "1000000003", "-1000.00");
        createAccount(AccountType.FIXED_DEPOSIT, customer.getId(), "1000000004", "12000.00");

        InterestService.Summary summary = interest.applyMonthlyInterest(admin, DECEMBER);

        assertEquals(money("12040.00"), balanceOf("1000000001"));  // +4%/12
        assertEquals(money("351.33"), balanceOf("1000000002"));    // +1.33 interest, -50 below-minimum fee
        assertEquals(money("-1020.00"), balanceOf("1000000003"));  // -2% overdraft fee
        assertEquals(money("12070.00"), balanceOf("1000000004"));  // +7%/12
        assertEquals(3, summary.interestPayments());
        assertEquals(money("111.33"), summary.totalInterest());
        assertEquals(2, summary.fees());
        assertEquals(money("70.00"), summary.totalFees());
    }

    @Test
    void frozenAccountsAreLeftAlone() throws Exception {
        createAccount(AccountType.SAVINGS, customer.getId(), "1000000001", "12000.00");
        tx.inTransaction(conn -> {
            accountDAO.updateStatus(conn, "1000000001", AccountStatus.FROZEN);
            return null;
        });

        interest.applyMonthlyInterest(admin, DECEMBER);

        assertEquals(money("12000.00"), balanceOf("1000000001"));
    }

    @Test
    void theSameMonthCanOnlyBeAppliedOnce() throws Exception {
        createAccount(AccountType.SAVINGS, customer.getId(), "1000000001", "12000.00");
        interest.applyMonthlyInterest(admin, DECEMBER);

        assertThrows(ValidationException.class, () -> interest.applyMonthlyInterest(admin, DECEMBER));

        assertEquals(money("12040.00"), balanceOf("1000000001"));
    }

    @Test
    void onlyAnAdminCanRunIt() {
        assertThrows(PermissionDeniedException.class, () -> interest.applyMonthlyInterest(customer, DECEMBER));
    }

    private static BigDecimal balanceOf(String number) throws Exception {
        return tx.inTransaction(conn -> accountDAO.findByNumber(conn, number)).orElseThrow().getBalance();
    }

    private static BigDecimal money(String value) {
        return new BigDecimal(value);
    }
}
