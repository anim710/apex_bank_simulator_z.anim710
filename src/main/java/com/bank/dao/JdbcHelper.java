package com.bank.dao;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Shared JDBC code for the DAOs, so each DAO only says WHAT to query, not the boilerplate of HOW.
 * Every query uses "?" placeholders: values are never glued into the SQL text (that prevents SQL injection).
 */
final class JdbcHelper {

    /** Fills in the "?" placeholders of a statement. */
    @FunctionalInterface
    interface ParamSetter {
        void set(PreparedStatement ps) throws SQLException;
    }

    /** Turns the current result row into an object. */
    @FunctionalInterface
    interface RowMapper<T> {
        T map(ResultSet rs) throws SQLException;
    }

    static final ParamSetter NO_PARAMS = ps -> { };

    private JdbcHelper() {
    }

    static <T> List<T> queryList(Connection conn, String sql, ParamSetter params, RowMapper<T> mapper)
            throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            params.set(ps);
            try (ResultSet rs = ps.executeQuery()) {
                List<T> rows = new ArrayList<>();
                while (rs.next()) {
                    rows.add(mapper.map(rs));
                }
                return rows;
            }
        }
    }

    static <T> Optional<T> queryOne(Connection conn, String sql, ParamSetter params, RowMapper<T> mapper)
            throws SQLException {
        List<T> rows = queryList(conn, sql, params, mapper);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }

    static int update(Connection conn, String sql, ParamSetter params) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            params.set(ps);
            return ps.executeUpdate();
        }
    }

    static void setNullableDecimal(PreparedStatement ps, int index, BigDecimal value) throws SQLException {
        if (value == null) {
            ps.setNull(index, Types.DECIMAL);
        } else {
            ps.setBigDecimal(index, value);
        }
    }
}
