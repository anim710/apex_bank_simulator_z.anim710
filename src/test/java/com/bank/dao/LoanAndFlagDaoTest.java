package com.bank.dao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.bank.model.AccountType;
import com.bank.model.FraudFlag;
import com.bank.model.Loan;
import com.bank.model.LoanStatus;
import com.bank.util.TimeUtil;

class LoanAndFlagDaoTest extends DatabaseTestSupport {

    @Test
    void loanIsSavedFoundAndUpdated() throws Exception {
        long owner = createCustomer("owner@example.com");
        createAccount(AccountType.SAVINGS, owner, "1000000001", "0.00");
        Loan request = new Loan(0, owner, "1000000001", new BigDecimal("12000.00"), new BigDecimal("0.12"),
                12, new BigDecimal("1066.19"), 0, LoanStatus.PENDING, TimeUtil.nowUtc());

        long id = tx.inTransaction(conn -> loanDAO.save(conn, request));
        tx.inTransaction(conn -> {
            loanDAO.update(conn, id, 1, LoanStatus.APPROVED);
            return null;
        });

        Loan loaded = tx.inTransaction(conn -> loanDAO.findById(conn, id)).orElseThrow();
        assertEquals(LoanStatus.APPROVED, loaded.status());
        assertEquals(1, loaded.paidInstallments());
        assertEquals(11, loaded.remainingInstallments());
        assertEquals(new BigDecimal("1066.19"), loaded.emi());
        assertEquals(1, tx.inTransaction(conn -> loanDAO.findByCustomer(conn, owner)).size());
        List<Loan> pending = tx.inTransaction(conn -> loanDAO.findByStatus(conn, LoanStatus.PENDING));
        assertTrue(pending.isEmpty());
    }

    @Test
    void fraudFlagsAreListedNewestFirst() throws Exception {
        long owner = createCustomer("owner@example.com");
        createAccount(AccountType.SAVINGS, owner, "1000000001", "0.00");
        tx.inTransaction(conn -> {
            fraudFlagDAO.save(conn, new FraudFlag(0, "1000000001", "first", TimeUtil.nowUtc().minusMinutes(1)));
            fraudFlagDAO.save(conn, new FraudFlag(0, "1000000001", "second", TimeUtil.nowUtc()));
            return null;
        });

        List<FraudFlag> flags = tx.inTransaction(conn -> fraudFlagDAO.findRecent(conn, 10));

        assertEquals(List.of("second", "first"), flags.stream().map(FraudFlag::reason).toList());
    }

    @Test
    void interestRunCanOnlyBeRecordedOncePerMonth() throws Exception {
        YearMonth december = YearMonth.of(2026, 12);

        boolean firstTime = tx.inTransaction(conn -> interestRunDAO.tryRecord(conn, december));
        boolean secondTime = tx.inTransaction(conn -> interestRunDAO.tryRecord(conn, december));

        assertTrue(firstTime);
        assertFalse(secondTime);
    }
}
