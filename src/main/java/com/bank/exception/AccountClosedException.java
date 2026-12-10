package com.bank.exception;

public class AccountClosedException extends BankException {

    public AccountClosedException(String accountNumber) {
        super("Account " + accountNumber + " is closed.");
    }
}
