package com.bank.controller;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.bank.model.Account;
import com.bank.model.AccountType;
import com.bank.model.Transaction;
import com.bank.util.TimeUtil;

/** Turns values into the text shown on screen, the same way on every screen. */
final class Formats {

    private Formats() {
    }

    static String money(BigDecimal amount) {
        return String.format("%,.2f", amount);
    }

    static String time(LocalDateTime utc) {
        return TimeUtil.formatLocal(utc);
    }

    static String typeName(AccountType type) {
        return switch (type) {
            case SAVINGS -> "Savings";
            case CURRENT -> "Current";
            case FIXED_DEPOSIT -> "Fixed deposit";
        };
    }

    static String accountLabel(Account account) {
        return account.getAccountNumber() + "  (" + typeName(account.getType()) + ", "
                + money(account.getBalance()) + ")";
    }

    /** Money out of this account gets a minus sign, money in a plus sign. */
    static String signedAmount(Transaction transaction) {
        return (transaction.isDebit() ? "-" : "+") + money(transaction.amount());
    }
}
