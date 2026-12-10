package com.bank.util;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.bank.model.Account;
import com.bank.model.AccountStatus;
import com.bank.model.AccountType;
import com.bank.model.CurrentAccount;
import com.bank.model.FixedDepositAccount;
import com.bank.model.SavingsAccount;

/**
 * Factory pattern: builds a new account of the right subclass, with the bank's standard terms.
 */
public final class AccountFactory {

    public static final BigDecimal SAVINGS_INTEREST_RATE = new BigDecimal("0.04");
    public static final BigDecimal SAVINGS_MIN_BALANCE = new BigDecimal("500.00");
    public static final BigDecimal SAVINGS_DAILY_WITHDRAW_LIMIT = new BigDecimal("50000.00");
    public static final BigDecimal CURRENT_OVERDRAFT_LIMIT = new BigDecimal("10000.00");
    public static final BigDecimal FD_INTEREST_RATE = new BigDecimal("0.07");
    public static final BigDecimal FD_EARLY_WITHDRAW_PENALTY = new BigDecimal("0.02");
    public static final int FD_LOCK_YEARS = 1;

    private AccountFactory() {
    }

    public static Account create(AccountType type, String accountNumber, long customerId,
                                 BigDecimal openingBalance, LocalDateTime now) {
        return switch (type) {
            case SAVINGS -> new SavingsAccount(accountNumber, customerId, openingBalance, AccountStatus.ACTIVE, now,
                    SAVINGS_INTEREST_RATE, SAVINGS_MIN_BALANCE, SAVINGS_DAILY_WITHDRAW_LIMIT);
            case CURRENT -> new CurrentAccount(accountNumber, customerId, openingBalance, AccountStatus.ACTIVE, now,
                    CURRENT_OVERDRAFT_LIMIT);
            case FIXED_DEPOSIT -> new FixedDepositAccount(accountNumber, customerId, openingBalance,
                    AccountStatus.ACTIVE, now, FD_INTEREST_RATE, now.toLocalDate().plusYears(FD_LOCK_YEARS),
                    FD_EARLY_WITHDRAW_PENALTY);
        };
    }
}
