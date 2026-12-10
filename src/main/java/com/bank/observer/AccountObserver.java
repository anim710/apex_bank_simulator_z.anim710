package com.bank.observer;

import java.math.BigDecimal;

import com.bank.model.Account;
import com.bank.model.TransactionType;

/**
 * Observer pattern: something that wants to hear about every money movement.
 * Observers register with the NotificationCenter, which calls them after each transaction.
 */
public interface AccountObserver {

    /**
     * @param account the account money moved in or out of, with its new balance
     * @param amount  how much moved
     */
    void onTransaction(Account account, TransactionType type, BigDecimal amount);
}
