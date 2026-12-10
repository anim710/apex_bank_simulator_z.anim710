package com.bank.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Optional;

import com.bank.model.Admin;
import com.bank.model.Customer;
import com.bank.model.Role;
import com.bank.model.User;
import com.bank.util.TimeUtil;

public class JdbcCustomerDAO implements CustomerDAO {

    private static final String SELECT =
            "SELECT id, name, email, phone, nid, pin_hash, failed_attempts, is_locked, role FROM customers";

    @Override
    public long save(Connection conn, User user) throws SQLException {
        String sql = "INSERT INTO customers (name, email, phone, nid, pin_hash, failed_attempts, is_locked, role,"
                + " created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, user.getName());
            ps.setString(2, user.getEmail());
            ps.setString(3, user.getPhone());
            ps.setString(4, user instanceof Customer customer ? customer.getNid() : null);
            ps.setString(5, user.getPinHash());
            ps.setInt(6, user.getFailedLoginAttempts());
            ps.setBoolean(7, user.isLocked());
            ps.setString(8, user.getRole().name());
            ps.setObject(9, TimeUtil.nowUtc());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return keys.getLong(1);
            }
        }
    }

    @Override
    public Optional<User> findById(Connection conn, long id) throws SQLException {
        return JdbcHelper.queryOne(conn, SELECT + " WHERE id = ?", ps -> ps.setLong(1, id), JdbcCustomerDAO::map);
    }

    @Override
    public Optional<User> findByEmail(Connection conn, String email) throws SQLException {
        return JdbcHelper.queryOne(conn, SELECT + " WHERE email = ?", ps -> ps.setString(1, email),
                JdbcCustomerDAO::map);
    }

    @Override
    public Optional<User> findByIdForUpdate(Connection conn, long id) throws SQLException {
        return JdbcHelper.queryOne(conn, SELECT + " WHERE id = ? FOR UPDATE", ps -> ps.setLong(1, id),
                JdbcCustomerDAO::map);
    }

    @Override
    public Optional<User> findByEmailForUpdate(Connection conn, String email) throws SQLException {
        return JdbcHelper.queryOne(conn, SELECT + " WHERE email = ? FOR UPDATE", ps -> ps.setString(1, email),
                JdbcCustomerDAO::map);
    }

    @Override
    public List<User> findAll(Connection conn) throws SQLException {
        return JdbcHelper.queryList(conn, SELECT + " ORDER BY id", JdbcHelper.NO_PARAMS, JdbcCustomerDAO::map);
    }

    @Override
    public void updateLoginState(Connection conn, long id, int failedAttempts, boolean locked) throws SQLException {
        JdbcHelper.update(conn, "UPDATE customers SET failed_attempts = ?, is_locked = ? WHERE id = ?", ps -> {
            ps.setInt(1, failedAttempts);
            ps.setBoolean(2, locked);
            ps.setLong(3, id);
        });
    }

    @Override
    public void updatePinHash(Connection conn, long id, String pinHash) throws SQLException {
        JdbcHelper.update(conn, "UPDATE customers SET pin_hash = ? WHERE id = ?", ps -> {
            ps.setString(1, pinHash);
            ps.setLong(2, id);
        });
    }

    @Override
    public boolean nidExists(Connection conn, String nid) throws SQLException {
        return JdbcHelper.queryOne(conn, "SELECT 1 FROM customers WHERE nid = ?", ps -> ps.setString(1, nid),
                rs -> true).isPresent();
    }

    @Override
    public boolean adminExists(Connection conn) throws SQLException {
        return JdbcHelper.queryOne(conn, "SELECT 1 FROM customers WHERE role = 'ADMIN' LIMIT 1",
                JdbcHelper.NO_PARAMS, rs -> true).isPresent();
    }

    private static User map(ResultSet rs) throws SQLException {
        long id = rs.getLong("id");
        String name = rs.getString("name");
        String email = rs.getString("email");
        String phone = rs.getString("phone");
        String pinHash = rs.getString("pin_hash");
        int failedAttempts = rs.getInt("failed_attempts");
        boolean locked = rs.getBoolean("is_locked");
        if (Role.valueOf(rs.getString("role")) == Role.ADMIN) {
            return new Admin(id, name, email, phone, pinHash, failedAttempts, locked);
        }
        return new Customer(id, name, email, phone, rs.getString("nid"), pinHash, failedAttempts, locked);
    }
}
