package com.bank.observer;

import java.math.BigDecimal;
import java.util.function.Consumer;

import com.bank.model.Account;
import com.bank.model.TransactionType;

/** Warns when a single withdrawal or outgoing transfer is at least a threshold amount. */
public class LargeWithdrawalAlert implements AccountObserver {

    private final BigDecimal threshold;
    private final Consumer<String> alerts;

    public LargeWithdrawalAlert(BigDecimal threshold, Consumer<String> alerts) {
        this.threshold = threshold;
        this.alerts = alerts;
    }

    @Override
    public void onTransaction(Account account, TransactionType type, BigDecimal amount) {
        boolean moneyOut = type == TransactionType.WITHDRAW || type == TransactionType.TRANSFER;
        if (moneyOut && amount.compareTo(threshold) >= 0) {
            alerts.accept("Large withdrawal: " + amount + " left account " + account.getAccountNumber() + ".");
        }
    }
}
