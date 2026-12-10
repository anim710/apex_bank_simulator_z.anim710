package com.bank.dao;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.time.YearMonth;

import com.bank.util.TimeUtil;

public class JdbcInterestRunDAO implements InterestRunDAO {

    @Override
    public boolean tryRecord(Connection conn, YearMonth month) throws SQLException {
        try {
            JdbcHelper.update(conn, "INSERT INTO interest_runs (run_month, applied_at) VALUES (?, ?)", ps -> {
                ps.setString(1, month.toString());
                ps.setObject(2, TimeUtil.nowUtc());
            });
            return true;
        } catch (SQLIntegrityConstraintViolationException alreadyRecorded) {
            return false;
        }
    }
}
