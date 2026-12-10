package com.bank.model;

public enum TransactionType {
    DEPOSIT,
    WITHDRAW,
    TRANSFER,
    INTEREST,
    FEE,
    /** Undoes an earlier row (admin correction). */
    REVERSAL
}
