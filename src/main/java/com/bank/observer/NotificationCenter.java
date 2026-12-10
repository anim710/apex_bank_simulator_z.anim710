package com.bank.observer;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import com.bank.model.Account;
import com.bank.model.TransactionType;

/**
 * The "subject" in the Observer pattern. Services publish each money movement here; every subscribed
 * observer decides for itself whether it is worth an alert. Alerts wait in an inbox until a screen
 * takes them to show to the user.
 */
public class NotificationCenter {

    private final List<AccountObserver> observers = new CopyOnWriteArrayList<>();
    private final List<String> inbox = new ArrayList<>();

    public void subscribe(AccountObserver observer) {
        observers.add(observer);
    }

    public void publish(Account account, TransactionType type, BigDecimal amount) {
        for (AccountObserver observer : observers) {
            observer.onTransaction(account, type, amount);
        }
    }

    public synchronized void addAlert(String message) {
        inbox.add(message);
    }

    /** Returns all waiting alerts and empties the inbox. */
    public synchronized List<String> takeAlerts() {
        List<String> alerts = List.copyOf(inbox);
        inbox.clear();
        return alerts;
    }
}
