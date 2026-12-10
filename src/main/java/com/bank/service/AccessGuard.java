package com.bank.service;

import com.bank.exception.PermissionDeniedException;
import com.bank.model.Account;
import com.bank.model.Role;
import com.bank.model.User;

/**
 * Permission checks used by every service. Screens hide buttons people can't use, but the real
 * check happens here, so a bug in a screen can never let a customer touch someone else's money.
 */
final class AccessGuard {

    private AccessGuard() {
    }

    static void requireAdmin(User user) throws PermissionDeniedException {
        if (user.getRole() != Role.ADMIN) {
            throw new PermissionDeniedException("Only an admin can do this.");
        }
    }

    static void requireOwner(User user, Account account) throws PermissionDeniedException {
        if (account.getCustomerId() != user.getId()) {
            throw new PermissionDeniedException("Account " + account.getAccountNumber() + " is not yours.");
        }
    }
}
