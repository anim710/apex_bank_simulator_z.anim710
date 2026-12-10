package com.bank.model;

public class Customer extends User {

    /** National ID number, or null for customers who registered before NIDs were collected. */
    private final String nid;

    public Customer(long id, String name, String email, String phone, String nid, String pinHash,
                    int failedLoginAttempts, boolean locked) {
        super(id, name, email, phone, pinHash, failedLoginAttempts, locked);
        this.nid = nid;
    }

    public String getNid() {
        return nid;
    }

    @Override
    public Role getRole() {
        return Role.CUSTOMER;
    }
}
