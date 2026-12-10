package com.bank.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

import com.bank.exception.InsufficientFundsException;
import com.bank.util.AccountFactory;

class CurrentAccountTest {

    @Test
    void canGoBelowZeroUpToTheOverdraftLimit() throws Exception {
        Account account = currentWith("1000.00");

        // 1000 balance + 10000 overdraft = 11000 available
        account.withdraw(money("11000.00"), BigDecimal.ZERO);

        assertEquals(money("-10000.00"), account.getBalance());
    }

    @Test
    void cannotGoPastTheOverdraftLimit() {
        Account account = currentWith("1000.00");

        assertThrows(InsufficientFundsException.class,
                () -> account.withdraw(money("11000.01"), BigDecimal.ZERO));
    }

    @Test
    void paysNoInterest() {
        assertEquals(BigDecimal.ZERO, currentWith("50000.00").calculateInterest());
    }

    @Test
    void chargesTwoPercentOfTheOverdrawnAmount() throws Exception {
        Account account = currentWith("0.00");
        account.withdraw(money("1000.00"), BigDecimal.ZERO);

        assertEquals(money("20.00"), account.monthlyPenalty());
        assertEquals(BigDecimal.ZERO, currentWith("5.00").monthlyPenalty());
    }

    private static Account currentWith(String balance) {
        return AccountFactory.create(AccountType.CURRENT, "2000000001", 1L, money(balance), LocalDateTime.now());
    }

    private static BigDecimal money(String value) {
        return new BigDecimal(value);
    }
}
