package com.bank.exception;

/**
 * An unexpected database problem (server down, broken SQL). Unchecked, because the user can't fix it:
 * the screen shows a general error and the details go to the log file.
 */
public class DataAccessException extends RuntimeException {

    public DataAccessException(String message, Throwable cause) {
        super(message, cause);
    }
}
