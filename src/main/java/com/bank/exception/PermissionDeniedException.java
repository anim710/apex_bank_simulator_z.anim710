package com.bank.exception;

/** The logged-in user tried something they are not allowed to do, like using someone else's account. */
public class PermissionDeniedException extends BankException {

    public PermissionDeniedException(String message) {
        super(message);
    }
}
