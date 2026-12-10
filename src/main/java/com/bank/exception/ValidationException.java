package com.bank.exception;

/** Bad input from the user, such as an empty name or a negative amount. */
public class ValidationException extends BankException {

    public ValidationException(String message) {
        super(message);
    }
}
