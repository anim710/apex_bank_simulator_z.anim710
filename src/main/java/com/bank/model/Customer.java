package com.bank.model;

public class Customer extends User {

    public Customer(long id, String name, String email, String phone, String pinHash,
                    int failedLoginAttempts, boolean locked) {
        super(id, name, email, phone, pinHash, failedLoginAttempts, locked);
    }

    @Override
    public Role getRole() {
        return Role.CUSTOMER;
    }
}
