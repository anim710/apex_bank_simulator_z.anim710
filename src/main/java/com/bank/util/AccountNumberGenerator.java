package com.bank.util;

import java.security.SecureRandom;

/** Makes random 10-digit account numbers. The service checks the database to make sure each one is new. */
public final class AccountNumberGenerator {

    private static final int LENGTH = 10;
    private static final SecureRandom RANDOM = new SecureRandom();

    private AccountNumberGenerator() {
    }

    public static String next() {
        StringBuilder number = new StringBuilder(LENGTH);
        number.append(1 + RANDOM.nextInt(9));  // never starts with 0
        for (int i = 1; i < LENGTH; i++) {
            number.append(RANDOM.nextInt(10));
        }
        return number.toString();
    }
}
