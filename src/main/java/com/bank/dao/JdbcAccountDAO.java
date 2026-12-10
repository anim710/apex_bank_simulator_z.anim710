package com.bank.dao;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import com.bank.model.Account;
import com.bank.model.AccountStatus;
import com.bank.model.AccountType;
import com.bank.model.CurrentAccount;
import com.bank.model.FixedDepositAccount;
import com.bank.model.SavingsAccount;

public class JdbcAccountDAO implements AccountDAO {

    private static final String SELECT = "SELECT account_number, customer_id, type, balance, status, interest_rate,"
            + " min_balance, daily_withdraw_limit, overdraft_limit, maturity_date, early_withdraw_penalty, created_at"
            + " FROM accounts";

    @Override
    public void save(Connection conn, Account account) throws SQLException {
        String sql = "INSERT INTO accounts (account_number, customer_id, type, balance, status, interest_rate,"
                + " min_balance, daily_withdraw_limit, overdraft_limit, maturity_date, early_withdraw_penalty,"
                + " created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        JdbcHelper.update(conn, sql, ps -> {
            ps.setString(1, account.getAccountNumber());
            ps.setLong(2, account.getCustomerId());
            ps.setString(3, account.getType().name());
            ps.setBigDecimal(4, account.getBalance());
            ps.setString(5, account.getStatus().name());

            // Each account type fills only its own columns; the rest stay NULL.
            BigDecimal interestRate = null;
            BigDecimal minBalance = null;
            BigDecimal dailyLimit = null;
            BigDecimal overdraftLimit = null;
            LocalDate maturityDate = null;
            BigDecimal earlyPenalty = null;
            if (account instanceof SavingsAccount savings) {
                interestRate = savings.getInterestRate();
                minBalance = savings.getMinBalance();
                dailyLimit = savings.getDailyWithdrawLimit();
            } else if (account instanceof CurrentAccount current) {
                overdraftLimit = current.getOverdraftLimit();
            } else if (account instanceof FixedDepositAccount fixed) {
                interestRate = fixed.getInterestRate();
                maturityDate = fixed.getMaturityDate();
                earlyPenalty = fixed.getEarlyWithdrawPenaltyRate();
            }
            JdbcHelper.setNullableDecimal(ps, 6, interestRate);
            JdbcHelper.setNullableDecimal(ps, 7, minBalance);
            JdbcHelper.setNullableDecimal(ps, 8, dailyLimit);
            JdbcHelper.setNullableDecimal(ps, 9, overdraftLimit);
            ps.setObject(10, maturityDate);
            JdbcHelper.setNullableDecimal(ps, 11, earlyPenalty);
            ps.setObject(12, account.getCreatedAt());
        });
    }

    @Override
    public Optional<Account> findByNumber(Connection conn, String accountNumber) throws SQLException {
        return JdbcHelper.queryOne(conn, SELECT + " WHERE account_number = ?",
                ps -> ps.setString(1, accountNumber), JdbcAccountDAO::map);
    }

    @Override
    public Optional<Account> findByNumberForUpdate(Connection conn, String accountNumber) throws SQLException {
        return JdbcHelper.queryOne(conn, SELECT + " WHERE account_number = ? FOR UPDATE",
                ps -> ps.setString(1, accountNumber), JdbcAccountDAO::map);
    }

    @Override
    public List<Account> findByCustomer(Connection conn, long customerId) throws SQLException {
        return JdbcHelper.queryList(conn, SELECT + " WHERE customer_id = ? ORDER BY created_at",
                ps -> ps.setLong(1, customerId), JdbcAccountDAO::map);
    }

    @Override
    public List<Account> findAll(Connection conn) throws SQLException {
        return JdbcHelper.queryList(conn, SELECT + " ORDER BY account_number", JdbcHelper.NO_PARAMS,
                JdbcAccountDAO::map);
    }

    @Override
    public List<Account> findAllActiveForUpdate(Connection conn) throws SQLException {
        return JdbcHelper.queryList(conn, SELECT + " WHERE status = 'ACTIVE' ORDER BY account_number FOR UPDATE",
                JdbcHelper.NO_PARAMS, JdbcAccountDAO::map);
    }

    @Override
    public void updateBalance(Connection conn, String accountNumber, BigDecimal balance) throws SQLException {
        JdbcHelper.update(conn, "UPDATE accounts SET balance = ? WHERE account_number = ?", ps -> {
            ps.setBigDecimal(1, balance);
            ps.setString(2, accountNumber);
        });
    }

    @Override
    public void updateStatus(Connection conn, String accountNumber, AccountStatus status) throws SQLException {
        JdbcHelper.update(conn, "UPDATE accounts SET status = ? WHERE account_number = ?", ps -> {
            ps.setString(1, status.name());
            ps.setString(2, accountNumber);
        });
    }

    @Override
    public BigDecimal totalDeposits(Connection conn) throws SQLException {
        return JdbcHelper.queryOne(conn,
                "SELECT COALESCE(SUM(balance), 0) FROM accounts WHERE status <> 'CLOSED' AND balance > 0",
                JdbcHelper.NO_PARAMS, rs -> rs.getBigDecimal(1)).orElse(BigDecimal.ZERO);
    }

    private static Account map(ResultSet rs) throws SQLException {
        String number = rs.getString("account_number");
        long customerId = rs.getLong("customer_id");
        BigDecimal balance = rs.getBigDecimal("balance");
        AccountStatus status = AccountStatus.valueOf(rs.getString("status"));
        LocalDateTime createdAt = rs.getObject("created_at", LocalDateTime.class);

        return switch (AccountType.valueOf(rs.getString("type"))) {
            case SAVINGS -> new SavingsAccount(number, customerId, balance, status, createdAt,
                    rs.getBigDecimal("interest_rate"), rs.getBigDecimal("min_balance"),
                    rs.getBigDecimal("daily_withdraw_limit"));
            case CURRENT -> new CurrentAccount(number, customerId, balance, status, createdAt,
                    rs.getBigDecimal("overdraft_limit"));
            case FIXED_DEPOSIT -> new FixedDepositAccount(number, customerId, balance, status, createdAt,
                    rs.getBigDecimal("interest_rate"), rs.getObject("maturity_date", LocalDate.class),
                    rs.getBigDecimal("early_withdraw_penalty"));
        };
    }
}
