package com.bank.dao;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

import com.bank.model.Loan;
import com.bank.model.LoanStatus;

public interface LoanDAO {

    /** Saves a new loan and returns its id. */
    long save(Connection conn, Loan loan) throws SQLException;

    Optional<Loan> findById(Connection conn, long id) throws SQLException;

    /** Like findById, but locks the loan until the transaction ends. */
    Optional<Loan> findByIdForUpdate(Connection conn, long id) throws SQLException;

    List<Loan> findByCustomer(Connection conn, long customerId) throws SQLException;

    List<Loan> findByStatus(Connection conn, LoanStatus status) throws SQLException;

    void update(Connection conn, long id, int paidInstallments, LoanStatus status) throws SQLException;
}
