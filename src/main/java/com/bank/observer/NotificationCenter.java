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
 * user never sees another user's alerts. Alerts stay until the customer logs out.
 */
public class NotificationCenter {

    /** Only the newest alerts are kept, so a long session can't fill up memory. */
    public static final int MAX_ALERTS_KEPT = 20;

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
        List<String> inbox = inboxes.computeIfAbsent(customerId, id -> new ArrayList<>());
        inbox.add(message);
        if (inbox.size() > MAX_ALERTS_KEPT) {
            inbox.remove(0);
        }
    }

    /** This customer's alerts, oldest first. Reading them does not remove them. */
    public synchronized List<String> alertsFor(long customerId) {
        return List.copyOf(inboxes.getOrDefault(customerId, List.of()));
    }

    /** Called at logout. */
    public synchronized void clearAlerts(long customerId) {
        inboxes.remove(customerId);
    }
}
