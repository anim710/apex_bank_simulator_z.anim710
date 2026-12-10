package com.bank.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

import com.bank.exception.AccountClosedException;
import com.bank.exception.AccountFrozenException;
import com.bank.exception.InsufficientFundsException;
import com.bank.exception.ValidationException;
import com.bank.exception.WithdrawLimitExceededException;
import com.bank.util.AccountFactory;

class SavingsAccountTest {

    private static final BigDecimal NOTHING_WITHDRAWN_TODAY = BigDecimal.ZERO;

    @Test
    void depositAddsToBalance() throws Exception {
        Account account = savingsWith("1000.00");

        account.deposit(money("250.50"));

        assertEquals(money("1250.50"), account.getBalance());
    }

    @Test
    void withdrawTakesFromBalance() throws Exception {
        Account account = savingsWith("1000.00");

        account.withdraw(money("400.00"), NOTHING_WITHDRAWN_TODAY);

        assertEquals(money("600.00"), account.getBalance());
    }

    @Test
    void withdrawingMoreThanBalanceFailsAndKeepsBalance() {
        Account account = savingsWith("100.00");

        assertThrows(InsufficientFundsException.class,
                () -> account.withdraw(money("100.01"), NOTHING_WITHDRAWN_TODAY));
        assertEquals(money("100.00"), account.getBalance());
    }

    @Test
    void withdrawingPastTheDailyLimitFails() {
        Account account = savingsWith("100000.00");
        BigDecimal alreadyWithdrawn = money("45000.00");

        assertThrows(WithdrawLimitExceededException.class,
                () -> account.withdraw(money("5000.01"), alreadyWithdrawn));
    }

    @Test
    void withdrawingExactlyUpToTheDailyLimitIsAllowed() throws Exception {
        Account account = savingsWith("100000.00");

        account.withdraw(money("5000.00"), money("45000.00"));

        assertEquals(money("95000.00"), account.getBalance());
    }

    @Test
    void zeroNegativeAndThreeDecimalAmountsAreRejected() {
        Account account = savingsWith("1000.00");

        assertThrows(ValidationException.class, () -> account.deposit(money("0")));
        assertThrows(ValidationException.class, () -> account.deposit(money("-5.00")));
        assertThrows(ValidationException.class, () -> account.deposit(money("1.005")));
    }

    @Test
    void frozenAccountRejectsMoneyUntilUnfrozen() throws Exception {
        Account account = savingsWith("1000.00");
        account.freeze();

        assertThrows(AccountFrozenException.class, () -> account.deposit(money("10.00")));

        account.unfreeze();
        account.deposit(money("10.00"));
        assertEquals(money("1010.00"), account.getBalance());
    }

    @Test
    void accountCanOnlyBeClosedWhenEmpty() throws Exception {
        Account account = savingsWith("10.00");

        assertThrows(ValidationException.class, account::close);

        account.withdraw(money("10.00"), NOTHING_WITHDRAWN_TODAY);
        account.close();
        assertEquals(AccountStatus.CLOSED, account.getStatus());
        assertThrows(AccountClosedException.class, () -> account.deposit(money("1.00")));
    }

    @Test
    void monthlyInterestIsYearlyRateDividedByTwelve() {
        Account account = savingsWith("12000.00");

        // 12000 x 4% / 12 = 40
        assertEquals(money("40.00"), account.calculateInterest());
    }

    @Test
    void penaltyAppliesOnlyBelowMinimumBalance() {
        assertEquals(SavingsAccount.BELOW_MINIMUM_FEE, savingsWith("499.99").monthlyPenalty());
        assertEquals(BigDecimal.ZERO, savingsWith("500.00").monthlyPenalty());
    }

    private static Account savingsWith(String balance) {
        return AccountFactory.create(AccountType.SAVINGS, "1000000001", 1L, money(balance), LocalDateTime.now());
    }

    private static BigDecimal money(String value) {
        return new BigDecimal(value);
    }
}
