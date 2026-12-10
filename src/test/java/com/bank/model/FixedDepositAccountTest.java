package com.bank.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

import com.bank.exception.InsufficientFundsException;
import com.bank.exception.ValidationException;

class FixedDepositAccountTest {

    private static final BigDecimal RATE = new BigDecimal("0.07");
    private static final BigDecimal PENALTY_RATE = new BigDecimal("0.02");

    @Test
    void rejectsNewDeposits() {
        Account account = fixedDeposit("10000.00", LocalDate.now().plusYears(1));

        assertThrows(ValidationException.class, () -> account.deposit(money("100.00")));
    }

    @Test
    void earlyWithdrawalCostsTwoPercent() {
        Account account = fixedDeposit("10000.00", LocalDate.now().plusMonths(6));

        assertEquals(money("20.00"), account.withdrawalPenalty(money("1000.00")));
    }

    @Test
    void noPenaltyOnceMatured() {
        Account account = fixedDeposit("10000.00", LocalDate.now());

        assertEquals(BigDecimal.ZERO, account.withdrawalPenalty(money("1000.00")));
    }

    @Test
    void cannotWithdrawWhenAmountPlusPenaltyIsMoreThanBalance() {
        Account account = fixedDeposit("1000.00", LocalDate.now().plusMonths(6));

        // 1000 + 2% penalty = 1020, but only 1000 is there
        assertThrows(InsufficientFundsException.class, () -> account.withdraw(money("1000.00"), BigDecimal.ZERO));
    }

    @Test
    void earnsMonthlyInterest() {
        Account account = fixedDeposit("12000.00", LocalDate.now().plusYears(1));

        // 12000 x 7% / 12 = 70
        assertEquals(money("70.00"), account.calculateInterest());
    }

    private static Account fixedDeposit(String balance, LocalDate maturityDate) {
        return new FixedDepositAccount("3000000001", 1L, money(balance), AccountStatus.ACTIVE,
                LocalDateTime.now(), RATE, maturityDate, PENALTY_RATE);
    }

    private static BigDecimal money(String value) {
        return new BigDecimal(value);
    }
}
