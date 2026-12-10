package com.bank.util;

import com.bank.model.User;

/** Remembers who is logged in, so every screen can ask "who is using the app right now?". */
public final class Session {

    private static User currentUser;

    private Session() {
    }

    public static synchronized void start(User user) {
        currentUser = user;
    }

    public static synchronized User currentUser() {
        if (currentUser == null) {
            throw new IllegalStateException("Nobody is logged in");
        }
        return currentUser;
    }

    public static synchronized void end() {
        currentUser = null;
    }
}
