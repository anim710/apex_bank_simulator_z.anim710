package com.bank.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.bank.exception.BankException;
import com.bank.exception.InsufficientFundsException;
import com.bank.exception.WithdrawLimitExceededException;

/**
 * Earns monthly interest. Has a daily withdrawal limit, and a monthly fee
 * when the balance is below the minimum.
 */
public class SavingsAccount extends Account {

    public static final BigDecimal BELOW_MINIMUM_FEE = new BigDecimal("50.00");

    private final BigDecimal interestRate;
    private final BigDecimal minBalance;
    private final BigDecimal dailyWithdrawLimit;

    public SavingsAccount(String accountNumber, long customerId, BigDecimal balance, AccountStatus status,
                          LocalDateTime createdAt, BigDecimal interestRate, BigDecimal minBalance,
                          BigDecimal dailyWithdrawLimit) {
        super(accountNumber, customerId, balance, status, createdAt);
        this.interestRate = interestRate;
        this.minBalance = minBalance;
        this.dailyWithdrawLimit = dailyWithdrawLimit;
    }

    @Override
    public AccountType getType() {
        return AccountType.SAVINGS;
    }

    @Override
    public BigDecimal calculateInterest() {
        return monthlyInterestAt(interestRate);
    }

    @Override
    protected void checkWithdrawRules(BigDecimal amount, BigDecimal withdrawnToday) throws BankException {
        if (amount.compareTo(getBalance()) > 0) {
            throw new InsufficientFundsException(getAccountNumber(), getBalance());
        }
        if (withdrawnToday.add(amount).compareTo(dailyWithdrawLimit) > 0) {
            throw new WithdrawLimitExceededException(dailyWithdrawLimit, dailyWithdrawLimit.subtract(withdrawnToday));
        }
    }

    @Override
    public BigDecimal monthlyPenalty() {
        return getBalance().compareTo(minBalance) < 0 ? BELOW_MINIMUM_FEE : BigDecimal.ZERO;
    }

    /** Yearly rate, e.g. 0.04 means 4% a year. */
    public BigDecimal getInterestRate() {
        return interestRate;
    }

    public BigDecimal getMinBalance() {
        return minBalance;
    }

    public BigDecimal getDailyWithdrawLimit() {
        return dailyWithdrawLimit;
    }
}
