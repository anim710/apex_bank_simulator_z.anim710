package com.bank.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;

import com.bank.exception.AccountClosedException;
import com.bank.exception.AccountFrozenException;
import com.bank.exception.BankException;
import com.bank.exception.InsufficientFundsException;
import com.bank.exception.ValidationException;
import com.bank.util.MoneyUtil;

/**
 * A bank account. The shared rules (amount must be positive, account must be active) live here.
 * Each account type adds its own rules by overriding the "check" and "penalty" methods.
 */
public abstract class Account {

    private static final BigDecimal MONTHS_PER_YEAR = BigDecimal.valueOf(12);

    private final String accountNumber;
    private final long customerId;
    private final LocalDateTime createdAt;
    private BigDecimal balance;
    private AccountStatus status;

    protected Account(String accountNumber, long customerId, BigDecimal balance,
                      AccountStatus status, LocalDateTime createdAt) {
        this.accountNumber = accountNumber;
        this.customerId = customerId;
        this.balance = MoneyUtil.round(balance);
        this.status = status;
        this.createdAt = createdAt;
    }

    public abstract AccountType getType();

    /** Interest this account earns for one month. Zero when the account type pays no interest. */
    public abstract BigDecimal calculateInterest();

    /** Type-specific rules for taking money out. Throws if the withdrawal is not allowed. */
    protected abstract void checkWithdrawRules(BigDecimal amount, BigDecimal withdrawnToday)
            throws BankException;

    /** Type-specific rules for putting money in. Most account types accept any deposit. */
    protected void checkDepositRules(BigDecimal amount) throws BankException {
    }

    /** Extra charge for taking this amount out right now. Zero unless an account type says otherwise. */
    public BigDecimal withdrawalPenalty(BigDecimal amount) {
        return BigDecimal.ZERO;
    }

    /** Charge for breaking the account's rules this month (for example a low balance). Zero by default. */
    public BigDecimal monthlyPenalty() {
        return BigDecimal.ZERO;
    }

    public void deposit(BigDecimal amount) throws BankException {
        MoneyUtil.requireValidAmount(amount);
        requireActive();
        checkDepositRules(amount);
        balance = balance.add(amount);
    }

    /**
     * Takes money out.
     *
     * @param withdrawnToday money already taken out of this account today, used for daily limits
     */
    public void withdraw(BigDecimal amount, BigDecimal withdrawnToday) throws BankException {
        MoneyUtil.requireValidAmount(amount);
        requireActive();
        checkWithdrawRules(amount, withdrawnToday);
        balance = balance.subtract(amount);
    }

    public void addInterest(BigDecimal interest) {
        requireNotNegative(interest);
        balance = balance.add(interest);
    }

    /** Takes a fee or penalty. A fee may push the balance below zero; that is the point of a penalty. */
    public void chargeFee(BigDecimal fee) {
        requireNotNegative(fee);
        balance = balance.subtract(fee);
    }

    /**
     * Admin correction: takes back money that came in by mistake. Daily limits and minimum balances do not
     * apply, but the money must still be in the account.
     */
    public void reverseIncoming(BigDecimal amount) throws BankException {
        MoneyUtil.requireValidAmount(amount);
        requireNotClosed();
        if (amount.compareTo(balance) > 0) {
            throw new InsufficientFundsException(accountNumber, balance);
        }
        balance = balance.subtract(amount);
    }

    /** Admin correction: gives back money that left by mistake. */
    public void reverseOutgoing(BigDecimal amount) throws BankException {
        MoneyUtil.requireValidAmount(amount);
        requireNotClosed();
        balance = balance.add(amount);
    }

    public void freeze() throws AccountClosedException {
        requireNotClosed();
        status = AccountStatus.FROZEN;
    }

    public void unfreeze() throws AccountClosedException {
        requireNotClosed();
        status = AccountStatus.ACTIVE;
    }

    public void close() throws BankException {
        requireNotClosed();
        if (balance.signum() != 0) {
            throw new ValidationException("Move the remaining balance (" + balance
                    + ") out of account " + accountNumber + " before closing it");
        }
        status = AccountStatus.CLOSED;
    }

    /** One month of interest at a yearly rate: balance x rate / 12. Negative balances earn nothing. */
    protected BigDecimal monthlyInterestAt(BigDecimal yearlyRate) {
        if (balance.signum() <= 0) {
            return BigDecimal.ZERO;
        }
        return balance.multiply(yearlyRate).divide(MONTHS_PER_YEAR, MoneyUtil.SCALE, RoundingMode.HALF_EVEN);
    }

    protected void requireActive() throws BankException {
        requireNotClosed();
        if (status == AccountStatus.FROZEN) {
            throw new AccountFrozenException(accountNumber);
        }
    }

    private void requireNotClosed() throws AccountClosedException {
        if (status == AccountStatus.CLOSED) {
            throw new AccountClosedException(accountNumber);
        }
    }

    private static void requireNotNegative(BigDecimal value) {
        if (value.signum() < 0) {
            throw new IllegalArgumentException("Value must not be negative: " + value);
        }
    }

    public String getAccountNumber() {
        return accountNumber;
    }

    public long getCustomerId() {
        return customerId;
    }

    public BigDecimal getBalance() {
        return balance;
    }

    public AccountStatus getStatus() {
        return status;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
