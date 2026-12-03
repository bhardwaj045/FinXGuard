package com.finxguard.backend.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;

import javax.sql.DataSource;

import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.stereotype.Repository;

import com.finxguard.backend.model.SystemConfig;

import jakarta.annotation.PostConstruct;

/**
 * Direct JDBC DAO responsible for persisting and loading runtime fraud detection configuration.
 */
@Repository
public class SystemConfigJdbcDao {

    private static final int CONFIG_ROW_ID = 1;

    private final DataSource dataSource;

    public SystemConfigJdbcDao(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @PostConstruct
    public void ensureSchemaAndDefaultRow() throws SQLException {
        Connection connection = DataSourceUtils.getConnection(dataSource);
        try (Statement stmt = connection.createStatement()) {
            stmt.execute("""
                    CREATE TABLE IF NOT EXISTS system_config (
                        id INT PRIMARY KEY,
                        ml_fraud_threshold DOUBLE PRECISION NOT NULL DEFAULT 0.90,
                        amount_anomaly_multiplier DOUBLE PRECISION NOT NULL DEFAULT 15.0,
                        min_user_history INT NOT NULL DEFAULT 3,
                        velocity_threshold INT NOT NULL DEFAULT 5,
                        velocity_window INT NOT NULL DEFAULT 60,
                        updated_by VARCHAR(320),
                        updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                    )
                    """);

            try (PreparedStatement checkStmt = connection.prepareStatement(
                    "SELECT COUNT(*) FROM system_config WHERE id = ?")) {
                checkStmt.setInt(1, CONFIG_ROW_ID);
                try (ResultSet rs = checkStmt.executeQuery()) {
                    if (rs.next() && rs.getInt(1) == 0) {
                        insertConfigRow(connection, new SystemConfig(), "system", LocalDateTime.now());
                    }
                }
            }
        } finally {
            DataSourceUtils.releaseConnection(connection, dataSource);
        }
    }

    public SystemConfig getConfig() throws SQLException {
        String sql = """
                SELECT ml_fraud_threshold, amount_anomaly_multiplier, min_user_history,
                       velocity_threshold, velocity_window, updated_by, updated_at
                FROM system_config
                WHERE id = ?
                """;
        Connection connection = DataSourceUtils.getConnection(dataSource);
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, CONFIG_ROW_ID);
            try (ResultSet rs = statement.executeQuery()) {
                if (rs.next()) {
                    return mapRow(rs);
                }
            }
        } finally {
            DataSourceUtils.releaseConnection(connection, dataSource);
        }
        return new SystemConfig();
    }

    public SystemConfig updateConfig(SystemConfig config, String updatedBy) throws SQLException {
        LocalDateTime now = LocalDateTime.now();
        String updateSql = """
                UPDATE system_config
                SET ml_fraud_threshold = ?,
                    amount_anomaly_multiplier = ?,
                    min_user_history = ?,
                    velocity_threshold = ?,
                    velocity_window = ?,
                    updated_by = ?,
                    updated_at = ?
                WHERE id = ?
                """;
        Connection connection = DataSourceUtils.getConnection(dataSource);
        try (PreparedStatement statement = connection.prepareStatement(updateSql)) {
            statement.setDouble(1, config.getMlFraudThreshold());
            statement.setDouble(2, config.getAmountAnomalyMultiplier());
            statement.setInt(3, config.getMinUserHistory());
            statement.setInt(4, config.getVelocityThreshold());
            statement.setInt(5, config.getVelocityWindow());
            statement.setString(6, updatedBy);
            statement.setTimestamp(7, Timestamp.valueOf(now));
            statement.setInt(8, CONFIG_ROW_ID);

            int updated = statement.executeUpdate();
            if (updated == 0) {
                insertConfigRow(connection, config, updatedBy, now);
            }
        } finally {
            DataSourceUtils.releaseConnection(connection, dataSource);
        }
        return getConfig();
    }

    private void insertConfigRow(
            Connection connection,
            SystemConfig config,
            String updatedBy,
            LocalDateTime timestamp) throws SQLException {
        String insertSql = """
                INSERT INTO system_config (
                    id, ml_fraud_threshold, amount_anomaly_multiplier,
                    min_user_history, velocity_threshold, velocity_window,
                    updated_by, updated_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """;
        try (PreparedStatement insertStmt = connection.prepareStatement(insertSql)) {
            insertStmt.setInt(1, CONFIG_ROW_ID);
            insertStmt.setDouble(2, config.getMlFraudThreshold());
            insertStmt.setDouble(3, config.getAmountAnomalyMultiplier());
            insertStmt.setInt(4, config.getMinUserHistory());
            insertStmt.setInt(5, config.getVelocityThreshold());
            insertStmt.setInt(6, config.getVelocityWindow());
            insertStmt.setString(7, updatedBy);
            insertStmt.setTimestamp(8, Timestamp.valueOf(timestamp));
            insertStmt.executeUpdate();
        }
    }

    private static SystemConfig mapRow(ResultSet rs) throws SQLException {
        SystemConfig config = new SystemConfig(
                rs.getDouble("ml_fraud_threshold"),
                rs.getDouble("amount_anomaly_multiplier"),
                rs.getInt("min_user_history"),
                rs.getInt("velocity_threshold"),
                rs.getInt("velocity_window"));
        config.setUpdatedBy(rs.getString("updated_by"));
        Timestamp updatedAt = rs.getTimestamp("updated_at");
        if (updatedAt != null) {
            config.setUpdatedAt(updatedAt.toLocalDateTime());
        }
        return config;
    }
}
