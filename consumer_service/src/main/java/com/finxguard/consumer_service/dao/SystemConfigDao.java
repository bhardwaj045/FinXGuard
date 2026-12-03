package com.finxguard.consumer_service.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

import javax.sql.DataSource;

import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.stereotype.Repository;

/**
 * Direct JDBC reader for runtime fraud detection thresholds persisted by admin configuration.
 */
@Repository
public class SystemConfigDao {

    public record FraudConfigSnapshot(
            double mlFraudThreshold,
            double amountAnomalyMultiplier,
            int minUserHistory,
            int velocityThreshold,
            int velocityWindow) {

        public static FraudConfigSnapshot defaults() {
            return new FraudConfigSnapshot(0.90, 15.0, 3, 5, 60);
        }
    }

    private final DataSource dataSource;

    public SystemConfigDao(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public FraudConfigSnapshot getConfig() {
        String sql = """
                SELECT ml_fraud_threshold, amount_anomaly_multiplier, min_user_history,
                       velocity_threshold, velocity_window
                FROM system_config
                WHERE id = 1
                """;
        Connection connection = DataSourceUtils.getConnection(dataSource);
        try (PreparedStatement stmt = connection.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {
            if (rs.next()) {
                return new FraudConfigSnapshot(
                        rs.getDouble("ml_fraud_threshold"),
                        rs.getDouble("amount_anomaly_multiplier"),
                        rs.getInt("min_user_history"),
                        rs.getInt("velocity_threshold"),
                        rs.getInt("velocity_window"));
            }
        } catch (SQLException ex) {
            // Fall back to default thresholds if table is not yet initialized in test/startup contexts
            return FraudConfigSnapshot.defaults();
        } finally {
            DataSourceUtils.releaseConnection(connection, dataSource);
        }
        return FraudConfigSnapshot.defaults();
    }

    public List<Double> findTopApprovedAmountsByUserId(String userId, int limit) {
        int safeLimit = Math.max(1, limit);
        String sql = """
                SELECT amount
                FROM transactions
                WHERE user_id = ? AND decision = 'APPROVED'
                ORDER BY amount DESC
                LIMIT ?
                """;
        List<Double> amounts = new ArrayList<>();
        Connection connection = DataSourceUtils.getConnection(dataSource);
        try (PreparedStatement stmt = connection.prepareStatement(sql)) {
            stmt.setString(1, userId);
            stmt.setInt(2, safeLimit);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    amounts.add(rs.getDouble("amount"));
                }
            }
        } catch (SQLException ex) {
            return amounts;
        } finally {
            DataSourceUtils.releaseConnection(connection, dataSource);
        }
        return amounts;
    }
}
