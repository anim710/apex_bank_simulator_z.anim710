package com.bank.observer;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import com.bank.model.Account;
import com.bank.model.TransactionType;

/**
 * The "subject" in the Observer pattern. Services publish each money movement here; every subscribed
 * observer decides for itself whether it is worth an alert. Each customer has their own inbox, so one
 * user never sees another user's alerts.
 */
public class NotificationCenter {

    private final List<AccountObserver> observers = new CopyOnWriteArrayList<>();
    private final Map<Long, List<String>> inboxes = new HashMap<>();

    public void subscribe(AccountObserver observer) {
        observers.add(observer);
    }

    public void publish(Account account, TransactionType type, BigDecimal amount) {
        for (AccountObserver observer : observers) {
            observer.onTransaction(account, type, amount);
        }
    }

    public synchronized void addAlert(long customerId, String message) {
        inboxes.computeIfAbsent(customerId, id -> new ArrayList<>()).add(message);
    }

    /** Returns this customer's waiting alerts and empties their inbox. */
    public synchronized List<String> takeAlerts(long customerId) {
        List<String> alerts = inboxes.remove(customerId);
        return alerts == null ? List.of() : List.copyOf(alerts);
    }
}
