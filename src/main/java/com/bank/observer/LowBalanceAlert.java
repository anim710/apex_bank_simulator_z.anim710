package com.bank.observer;

import java.math.BigDecimal;
import java.util.function.Consumer;

import com.bank.model.Account;
import com.bank.model.TransactionType;

/** Warns when money leaves an account and the balance ends up below a threshold. */
public class LowBalanceAlert implements AccountObserver {

    private final BigDecimal threshold;
    private final Consumer<String> alerts;

    public LowBalanceAlert(BigDecimal threshold, Consumer<String> alerts) {
        this.threshold = threshold;
        this.alerts = alerts;
    }

    @Override
    public void onTransaction(Account account, TransactionType type, BigDecimal amount) {
        boolean moneyLeft = type == TransactionType.WITHDRAW || type == TransactionType.TRANSFER
                || type == TransactionType.FEE;
        if (moneyLeft && account.getBalance().compareTo(threshold) < 0) {
            alerts.accept("Low balance: account " + account.getAccountNumber() + " has only "
                    + account.getBalance() + " left.");
        }
    }
}
