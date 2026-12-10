package com.bank.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * One line in an account's history. A record is a read-only data class: Java writes the
 * constructor, getters (id(), amount(), ...), equals and toString for us.
 *
 * @param accountNumber the account whose history this line belongs to
 * @param fromAccount   where the money came from (null for deposits and interest)
 * @param toAccount     where the money went (null for withdrawals and fees)
 * @param createdAt     time in UTC
 */
public record Transaction(long id, String accountNumber, TransactionType type, BigDecimal amount,
                          String fromAccount, String toAccount, BigDecimal balanceAfter,
                          LocalDateTime createdAt) {

    /** True when money left this account. */
    public boolean isDebit() {
        return accountNumber.equals(fromAccount);
    }
}
