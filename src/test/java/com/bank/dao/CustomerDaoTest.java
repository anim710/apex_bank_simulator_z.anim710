package com.bank.dao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLIntegrityConstraintViolationException;

import org.junit.jupiter.api.Test;

import com.bank.exception.DataAccessException;
import com.bank.model.Admin;
import com.bank.model.Customer;
import com.bank.model.User;

class CustomerDaoTest extends DatabaseTestSupport {

    @Test
    void savedCustomerCanBeFoundByEmail() throws Exception {
        long id = createCustomer("rahim@example.com");

        User found = tx.inTransaction(conn -> customerDAO.findByEmail(conn, "rahim@example.com")).orElseThrow();

        assertEquals(id, found.getId());
        assertInstanceOf(Customer.class, found);
        assertEquals("Test User", found.getName());
        assertEquals(0, found.getFailedLoginAttempts());
        assertFalse(found.isLocked());
    }

    @Test
    void adminRowLoadsAsAdmin() throws Exception {
        assertFalse(tx.inTransaction(customerDAO::adminExists));

        Admin admin = new Admin(0, "Boss", "admin@example.com", "01800000000", FAKE_PIN_HASH, 0, false);
        long id = tx.inTransaction(conn -> customerDAO.save(conn, admin));

        assertInstanceOf(Admin.class, tx.inTransaction(conn -> customerDAO.findById(conn, id)).orElseThrow());
        assertTrue(tx.inTransaction(customerDAO::adminExists));
    }

    @Test
    void loginStateAndPinAreUpdated() throws Exception {
        long id = createCustomer("karim@example.com");
        String newHash = "y".repeat(60);

        tx.inTransaction(conn -> {
            customerDAO.updateLoginState(conn, id, 3, true);
            customerDAO.updatePinHash(conn, id, newHash);
            return null;
        });

        User found = tx.inTransaction(conn -> customerDAO.findById(conn, id)).orElseThrow();
        assertEquals(3, found.getFailedLoginAttempts());
        assertTrue(found.isLocked());
        assertEquals(newHash, found.getPinHash());
    }

    @Test
    void databaseRejectsDuplicateEmail() throws Exception {
        createCustomer("same@example.com");

        DataAccessException error = assertThrows(DataAccessException.class, () -> createCustomer("same@example.com"));
        assertInstanceOf(SQLIntegrityConstraintViolationException.class, error.getCause());
    }
}
