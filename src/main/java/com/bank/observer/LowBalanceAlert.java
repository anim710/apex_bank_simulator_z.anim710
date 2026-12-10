package com.bank.observer;

import java.math.BigDecimal;
import java.util.function.BiConsumer;

import com.bank.model.Account;
import com.bank.model.TransactionType;

/** Warns when money leaves an account and the balance ends up below a threshold. */
public class LowBalanceAlert implements AccountObserver {

    private final BigDecimal threshold;
    /** Receives (owner customer id, message). */
    private final BiConsumer<Long, String> alerts;

    public LowBalanceAlert(BigDecimal threshold, BiConsumer<Long, String> alerts) {
        this.threshold = threshold;
        this.alerts = alerts;
    }

    @Override
    public void onTransaction(Account account, TransactionType type, BigDecimal amount) {
        boolean moneyLeft = type == TransactionType.WITHDRAW || type == TransactionType.TRANSFER
                || type == TransactionType.FEE;
        if (moneyLeft && account.getBalance().compareTo(threshold) < 0) {
            alerts.accept(account.getCustomerId(), "Low balance: account " + account.getAccountNumber() + " has only "
                    + account.getBalance() + " left.");
        }
    }
}
