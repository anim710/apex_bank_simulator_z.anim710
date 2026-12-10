package com.bank.dao;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;

import com.bank.model.FraudFlag;

public class JdbcFraudFlagDAO implements FraudFlagDAO {

    @Override
    public void save(Connection conn, FraudFlag flag) throws SQLException {
        JdbcHelper.update(conn, "INSERT INTO fraud_flags (account_number, reason, created_at) VALUES (?, ?, ?)",
                ps -> {
                    ps.setString(1, flag.accountNumber());
                    ps.setString(2, flag.reason());
                    ps.setObject(3, flag.createdAt());
                });
    }

    @Override
    public List<FraudFlag> findRecent(Connection conn, int limit) throws SQLException {
        return JdbcHelper.queryList(conn,
                "SELECT id, account_number, reason, created_at FROM fraud_flags ORDER BY created_at DESC, id DESC"
                        + " LIMIT ?",
                ps -> ps.setInt(1, limit),
                rs -> new FraudFlag(rs.getLong("id"), rs.getString("account_number"), rs.getString("reason"),
                        rs.getObject("created_at", LocalDateTime.class)));
    }
}
