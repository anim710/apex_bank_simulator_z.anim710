package com.bank.exception;

public class AccountLockedException extends BankException {

    public AccountLockedException() {
        super("This login is locked after too many wrong PINs. Ask an admin to unlock it.");
    }
}
