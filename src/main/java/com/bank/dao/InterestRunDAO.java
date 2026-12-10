package com.bank.dao;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.YearMonth;

public interface InterestRunDAO {

    /**
     * Records that monthly interest ran for this month.
     *
     * @return false if it was already recorded, meaning interest must not be applied again
     */
    boolean tryRecord(Connection conn, YearMonth month) throws SQLException;
}
