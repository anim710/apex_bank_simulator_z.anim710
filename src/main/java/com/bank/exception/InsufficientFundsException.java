package com.bank.exception;

import java.math.BigDecimal;

public class InsufficientFundsException extends BankException {

    public InsufficientFundsException(String accountNumber, BigDecimal available) {
        super("Not enough money in account " + accountNumber + ". Available: " + available);
    }
}
