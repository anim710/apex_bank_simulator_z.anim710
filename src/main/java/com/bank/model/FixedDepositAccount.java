package com.bank.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;

import com.bank.exception.BankException;
import com.bank.exception.InsufficientFundsException;
import com.bank.exception.ValidationException;
import com.bank.util.MoneyUtil;

/**
 * Money is put in once, when the account is opened, and earns a higher interest rate.
 * Taking money out before the maturity date costs a penalty.
 */
public class FixedDepositAccount extends Account {

    private final BigDecimal interestRate;
    private final LocalDate maturityDate;
    private final BigDecimal earlyWithdrawPenaltyRate;

    public FixedDepositAccount(String accountNumber, long customerId, BigDecimal balance, AccountStatus status,
                               LocalDateTime createdAt, BigDecimal interestRate, LocalDate maturityDate,
                               BigDecimal earlyWithdrawPenaltyRate) {
        super(accountNumber, customerId, balance, status, createdAt);
        this.interestRate = interestRate;
        this.maturityDate = maturityDate;
        this.earlyWithdrawPenaltyRate = earlyWithdrawPenaltyRate;
    }

    @Override
    public AccountType getType() {
        return AccountType.FIXED_DEPOSIT;
    }

    @Override
    public BigDecimal calculateInterest() {
        return monthlyInterestAt(interestRate);
    }

    @Override
    protected void checkDepositRules(BigDecimal amount) throws BankException {
        throw new ValidationException("A fixed deposit can't take new deposits. Open a new fixed deposit instead.");
    }

    @Override
    protected void checkWithdrawRules(BigDecimal amount, BigDecimal withdrawnToday) throws BankException {
        BigDecimal totalCost = amount.add(withdrawalPenalty(amount));
        if (totalCost.compareTo(getBalance()) > 0) {
            throw new InsufficientFundsException(getAccountNumber(), getBalance());
        }
    }

    @Override
    public BigDecimal withdrawalPenalty(BigDecimal amount) {
        if (isMatured()) {
            return BigDecimal.ZERO;
        }
        return amount.multiply(earlyWithdrawPenaltyRate).setScale(MoneyUtil.SCALE, RoundingMode.HALF_EVEN);
    }

    public boolean isMatured() {
        return !LocalDate.now().isBefore(maturityDate);
    }

    public BigDecimal getInterestRate() {
        return interestRate;
    }

    public LocalDate getMaturityDate() {
        return maturityDate;
    }

    public BigDecimal getEarlyWithdrawPenaltyRate() {
        return earlyWithdrawPenaltyRate;
    }
}
