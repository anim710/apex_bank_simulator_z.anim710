package com.bank.exception;

/**
 * Parent of every "expected" problem, like a wrong PIN or not enough money.
 * The message is written for the user, so screens can show it as-is.
 */
public class BankException extends Exception {

    public BankException(String message) {
        super(message);
    }
}
