package com.bank.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;

import com.bank.exception.BankException;
import com.bank.exception.InsufficientFundsException;
import com.bank.util.MoneyUtil;

/**
 * Pays no interest, but may go below zero up to the overdraft limit.
 * Each month the bank charges a fee on the money that is overdrawn.
 */
public class CurrentAccount extends Account {

    /** 2% of the overdrawn amount, charged once a month. */
    public static final BigDecimal OVERDRAFT_FEE_RATE = new BigDecimal("0.02");

    private final BigDecimal overdraftLimit;

    public CurrentAccount(String accountNumber, long customerId, BigDecimal balance, AccountStatus status,
                          LocalDateTime createdAt, BigDecimal overdraftLimit) {
        super(accountNumber, customerId, balance, status, createdAt);
        this.overdraftLimit = overdraftLimit;
    }

    @Override
    public AccountType getType() {
        return AccountType.CURRENT;
    }

    @Override
    public BigDecimal calculateInterest() {
        return BigDecimal.ZERO;
    }

    @Override
    protected void checkWithdrawRules(BigDecimal amount, BigDecimal withdrawnToday) throws BankException {
        BigDecimal available = getBalance().add(overdraftLimit);
        if (amount.compareTo(available) > 0) {
            throw new InsufficientFundsException(getAccountNumber(), available);
        }
    }

    @Override
    public BigDecimal monthlyPenalty() {
        if (getBalance().signum() >= 0) {
            return BigDecimal.ZERO;
        }
        return getBalance().negate().multiply(OVERDRAFT_FEE_RATE).setScale(MoneyUtil.SCALE, RoundingMode.HALF_EVEN);
    }

    public BigDecimal getOverdraftLimit() {
        return overdraftLimit;
    }
}
