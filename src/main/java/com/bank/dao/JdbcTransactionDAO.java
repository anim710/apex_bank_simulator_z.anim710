package com.bank.dao;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;

import com.bank.model.Transaction;
import com.bank.model.TransactionType;

public class JdbcTransactionDAO implements TransactionDAO {

    private static final String SELECT = "SELECT id, account_number, type, amount, from_account, to_account,"
            + " balance_after, created_at FROM transactions";

    @Override
    public void save(Connection conn, Transaction transaction) throws SQLException {
        String sql = "INSERT INTO transactions (account_number, type, amount, from_account, to_account,"
                + " balance_after, created_at) VALUES (?, ?, ?, ?, ?, ?, ?)";
        JdbcHelper.update(conn, sql, ps -> {
            ps.setString(1, transaction.accountNumber());
            ps.setString(2, transaction.type().name());
            ps.setBigDecimal(3, transaction.amount());
            ps.setString(4, transaction.fromAccount());
            ps.setString(5, transaction.toAccount());
            ps.setBigDecimal(6, transaction.balanceAfter());
            ps.setObject(7, transaction.createdAt());
        });
    }

    @Override
    public List<Transaction> findRecent(Connection conn, String accountNumber, int limit) throws SQLException {
        return JdbcHelper.queryList(conn,
                SELECT + " WHERE account_number = ? ORDER BY created_at DESC, id DESC LIMIT ?", ps -> {
                    ps.setString(1, accountNumber);
                    ps.setInt(2, limit);
                }, JdbcTransactionDAO::map);
    }

    @Override
    public List<Transaction> search(Connection conn, String accountNumber, LocalDateTime fromUtc,
                                    LocalDateTime toUtc, TransactionType typeOrNull) throws SQLException {
        String typeFilter = typeOrNull == null ? "" : " AND type = ?";
        String sql = SELECT + " WHERE account_number = ? AND created_at >= ? AND created_at < ?" + typeFilter
                + " ORDER BY created_at, id";
        return JdbcHelper.queryList(conn, sql, ps -> {
            ps.setString(1, accountNumber);
            ps.setObject(2, fromUtc);
            ps.setObject(3, toUtc);
            if (typeOrNull != null) {
                ps.setString(4, typeOrNull.name());
            }
        }, JdbcTransactionDAO::map);
    }

    @Override
    public BigDecimal sumOutgoingSince(Connection conn, String accountNumber, LocalDateTime sinceUtc)
            throws SQLException {
        String sql = "SELECT COALESCE(SUM(amount), 0) FROM transactions WHERE account_number = ?"
                + " AND from_account = ? AND type IN ('WITHDRAW', 'TRANSFER') AND created_at >= ?";
        return JdbcHelper.queryOne(conn, sql, ps -> {
            ps.setString(1, accountNumber);
            ps.setString(2, accountNumber);
            ps.setObject(3, sinceUtc);
        }, rs -> rs.getBigDecimal(1)).orElse(BigDecimal.ZERO);
    }

    @Override
    public int countWithdrawalsSince(Connection conn, String accountNumber, LocalDateTime sinceUtc)
            throws SQLException {
        String sql = "SELECT COUNT(*) FROM transactions WHERE account_number = ? AND type = 'WITHDRAW'"
                + " AND created_at >= ?";
        return JdbcHelper.queryOne(conn, sql, ps -> {
            ps.setString(1, accountNumber);
            ps.setObject(2, sinceUtc);
        }, rs -> rs.getInt(1)).orElse(0);
    }

    private static Transaction map(ResultSet rs) throws SQLException {
        return new Transaction(
                rs.getLong("id"),
                rs.getString("account_number"),
                TransactionType.valueOf(rs.getString("type")),
                rs.getBigDecimal("amount"),
                rs.getString("from_account"),
                rs.getString("to_account"),
                rs.getBigDecimal("balance_after"),
                rs.getObject("created_at", LocalDateTime.class));
    }
}
