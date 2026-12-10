package com.bank.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import com.bank.model.Loan;
import com.bank.model.LoanStatus;

public class JdbcLoanDAO implements LoanDAO {

    private static final String SELECT = "SELECT id, customer_id, account_number, amount, rate, months, emi,"
            + " paid_installments, status, created_at FROM loans";

    @Override
    public long save(Connection conn, Loan loan) throws SQLException {
        String sql = "INSERT INTO loans (customer_id, account_number, amount, rate, months, emi, paid_installments,"
                + " status, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, loan.customerId());
            ps.setString(2, loan.accountNumber());
            ps.setBigDecimal(3, loan.amount());
            ps.setBigDecimal(4, loan.interestRate());
            ps.setInt(5, loan.months());
            ps.setBigDecimal(6, loan.emi());
            ps.setInt(7, loan.paidInstallments());
            ps.setString(8, loan.status().name());
            ps.setObject(9, loan.createdAt());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return keys.getLong(1);
            }
        }
    }

    @Override
    public Optional<Loan> findById(Connection conn, long id) throws SQLException {
        return JdbcHelper.queryOne(conn, SELECT + " WHERE id = ?", ps -> ps.setLong(1, id), JdbcLoanDAO::map);
    }

    @Override
    public Optional<Loan> findByIdForUpdate(Connection conn, long id) throws SQLException {
        return JdbcHelper.queryOne(conn, SELECT + " WHERE id = ? FOR UPDATE", ps -> ps.setLong(1, id),
                JdbcLoanDAO::map);
    }

    @Override
    public List<Loan> findByCustomer(Connection conn, long customerId) throws SQLException {
        return JdbcHelper.queryList(conn, SELECT + " WHERE customer_id = ? ORDER BY created_at DESC",
                ps -> ps.setLong(1, customerId), JdbcLoanDAO::map);
    }

    @Override
    public List<Loan> findByStatus(Connection conn, LoanStatus status) throws SQLException {
        return JdbcHelper.queryList(conn, SELECT + " WHERE status = ? ORDER BY created_at",
                ps -> ps.setString(1, status.name()), JdbcLoanDAO::map);
    }

    @Override
    public void update(Connection conn, long id, int paidInstallments, LoanStatus status) throws SQLException {
        JdbcHelper.update(conn, "UPDATE loans SET paid_installments = ?, status = ? WHERE id = ?", ps -> {
            ps.setInt(1, paidInstallments);
            ps.setString(2, status.name());
            ps.setLong(3, id);
        });
    }

    private static Loan map(ResultSet rs) throws SQLException {
        return new Loan(
                rs.getLong("id"),
                rs.getLong("customer_id"),
                rs.getString("account_number"),
                rs.getBigDecimal("amount"),
                rs.getBigDecimal("rate"),
                rs.getInt("months"),
                rs.getBigDecimal("emi"),
                rs.getInt("paid_installments"),
                LoanStatus.valueOf(rs.getString("status")),
                rs.getObject("created_at", LocalDateTime.class));
    }
}
