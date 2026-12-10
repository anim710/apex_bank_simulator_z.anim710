package com.bank.dao;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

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
    public void saveReversal(Connection conn, Transaction reversal, long reversesId) throws SQLException {
        String sql = "INSERT INTO transactions (account_number, type, amount, from_account, to_account,"
                + " balance_after, created_at, reverses_id) VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
        JdbcHelper.update(conn, sql, ps -> {
            ps.setString(1, reversal.accountNumber());
            ps.setString(2, TransactionType.REVERSAL.name());
            ps.setBigDecimal(3, reversal.amount());
            ps.setString(4, reversal.fromAccount());
            ps.setString(5, reversal.toAccount());
            ps.setBigDecimal(6, reversal.balanceAfter());
            ps.setObject(7, reversal.createdAt());
            ps.setLong(8, reversesId);
        });
    }

    @Override
    public Optional<Transaction> findById(Connection conn, long id) throws SQLException {
        return JdbcHelper.queryOne(conn, SELECT + " WHERE id = ?", ps -> ps.setLong(1, id), JdbcTransactionDAO::map);
    }

    @Override
    public Optional<Transaction> findTransferPartner(Connection conn, Transaction transfer) throws SQLException {
        long partnerId = transfer.isDebit() ? transfer.id() + 1 : transfer.id() - 1;
        String sql = SELECT + " WHERE id = ? AND type = 'TRANSFER' AND from_account = ? AND to_account = ?"
                + " AND amount = ?";
        return JdbcHelper.queryOne(conn, sql, ps -> {
            ps.setLong(1, partnerId);
            ps.setString(2, transfer.fromAccount());
            ps.setString(3, transfer.toAccount());
            ps.setBigDecimal(4, transfer.amount());
        }, JdbcTransactionDAO::map);
    }

    @Override
    public boolean isReversed(Connection conn, long id) throws SQLException {
        return JdbcHelper.queryOne(conn, "SELECT 1 FROM transactions WHERE reverses_id = ?",
                ps -> ps.setLong(1, id), rs -> true).isPresent();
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
