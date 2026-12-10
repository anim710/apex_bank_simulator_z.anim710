package com.bank.util;

import org.mindrot.jbcrypt.BCrypt;

/**
 * Hashes PINs with BCrypt. We never store the PIN itself, only its hash, so even someone
 * who reads the database can't see anyone's PIN.
 */
public final class PasswordUtil {

    /** Work factor: each +1 doubles the time to hash. 12 takes about a quarter of a second. */
    private static final int COST = 12;

    private PasswordUtil() {
    }

    public static String hash(String pin) {
        return BCrypt.hashpw(pin, BCrypt.gensalt(COST));
    }

    public static boolean verify(String pin, String hash) {
        return BCrypt.checkpw(pin, hash);
    }
}
