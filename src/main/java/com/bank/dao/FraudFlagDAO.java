package com.bank.dao;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;

import com.bank.model.FraudFlag;

public interface FraudFlagDAO {

    void save(Connection conn, FraudFlag flag) throws SQLException;

    /** Newest first. */
    List<FraudFlag> findRecent(Connection conn, int limit) throws SQLException;
}
