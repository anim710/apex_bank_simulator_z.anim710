package com.bank.model;

/**
 * Someone who can log in. Customer and Admin are the two kinds of user.
 *
 * A User object never changes after it is created. To change a user (for example after a wrong PIN),
 * the service writes the change to the database and loads the user again.
 */
public abstract class User {

    private final long id;
    private final String name;
    private final String email;
    private final String phone;
    private final String pinHash;
    private final int failedLoginAttempts;
    private final boolean locked;

    protected User(long id, String name, String email, String phone, String pinHash,
                   int failedLoginAttempts, boolean locked) {
        this.id = id;
        this.name = name;
        this.email = email;
        this.phone = phone;
        this.pinHash = pinHash;
        this.failedLoginAttempts = failedLoginAttempts;
        this.locked = locked;
    }

    public abstract Role getRole();

    public long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getEmail() {
        return email;
    }

    public String getPhone() {
        return phone;
    }

    public String getPinHash() {
        return pinHash;
    }

    public int getFailedLoginAttempts() {
        return failedLoginAttempts;
    }

    public boolean isLocked() {
        return locked;
    }
}
