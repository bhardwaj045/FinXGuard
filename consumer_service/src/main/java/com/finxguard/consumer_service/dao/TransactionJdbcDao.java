package com.finxguard.consumer_service.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import javax.sql.DataSource;

import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.stereotype.Repository;

import com.finxguard.consumer_service.model.Transaction;

@Repository
public class TransactionJdbcDao {

    private final DataSource dataSource;

    public TransactionJdbcDao(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    private Connection getConnection() {
        return DataSourceUtils.getConnection(dataSource);
    }

    private void releaseConnection(Connection conn) {
        DataSourceUtils.releaseConnection(conn, dataSource);
    }

    public boolean existsByTransactionId(String transactionId) throws SQLException {
        String sql = "SELECT 1 FROM transactions WHERE transaction_id = ? LIMIT 1";

        Connection connection = getConnection();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, transactionId);

            try (ResultSet rs = statement.executeQuery()) {
                return rs.next();
            }
        } finally {
            releaseConnection(connection);
        }
    }

    public Transaction saveTransaction(Transaction tx) throws SQLException {
        String sql = """
                INSERT INTO transactions (
                    transaction_id, user_id, card_id, amount, currency,
                    merchant_id, merchant_category, country, city, device_id,
                    ip_address, channel, transaction_time, fraud_probability,
                    rule_flag, rule_score, risk_score, status, decision,
                    decision_reasons, model_version, processed_at, created_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;

        Connection connection = getConnection();
        try (PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, tx.getTransactionId());
            statement.setString(2, tx.getUserId());
            statement.setString(3, tx.getCardId() != null ? tx.getCardId() : "card_" + tx.getUserId());
            statement.setDouble(4, tx.getAmount() != null ? tx.getAmount() : 0.0);
            statement.setString(5, tx.getCurrency() != null ? tx.getCurrency() : "INR");
            statement.setString(6, tx.getMerchantId() != null ? tx.getMerchantId() : "merchant_101");
            statement.setString(7, tx.getMerchantCategory() != null ? tx.getMerchantCategory() : "RETAIL");
            statement.setString(8, tx.getCountry() != null ? tx.getCountry() : "IN");
            statement.setString(9, tx.getCity() != null ? tx.getCity() : "Mumbai");
            statement.setString(10, tx.getDeviceId() != null ? tx.getDeviceId() : "device_default");
            statement.setString(11, tx.getIpAddress() != null ? tx.getIpAddress() : "127.0.0.1");
            statement.setString(12, tx.getChannel() != null ? tx.getChannel() : "WEB");

            LocalDateTime txTime = tx.getTransactionTime() != null ? tx.getTransactionTime() : LocalDateTime.now();
            statement.setTimestamp(13, Timestamp.valueOf(txTime));

            if (tx.getFraudProbability() != null) {
                statement.setDouble(14, tx.getFraudProbability());
            } else {
                statement.setNull(14, java.sql.Types.DOUBLE);
            }

            statement.setBoolean(15, tx.getRuleFlag() != null && tx.getRuleFlag());
            statement.setInt(16, tx.getRuleScore() != null ? tx.getRuleScore() : 0);
            statement.setInt(17, tx.getRiskScore() != null ? tx.getRiskScore() : 0);
            statement.setString(18, tx.getStatus() != null ? tx.getStatus() : "APPROVED");
            statement.setString(19, tx.getDecision() != null ? tx.getDecision() : "APPROVED");
            statement.setString(20, tx.getDecisionReasons());
            statement.setString(21, tx.getModelVersion() != null ? tx.getModelVersion() : "v1");

            LocalDateTime procAt = tx.getProcessedAt() != null ? tx.getProcessedAt() : LocalDateTime.now();
            statement.setTimestamp(22, Timestamp.valueOf(procAt));

            LocalDateTime createAt = tx.getCreatedAt() != null ? tx.getCreatedAt() : LocalDateTime.now();
            statement.setTimestamp(23, Timestamp.valueOf(createAt));

            statement.executeUpdate();

            try (ResultSet generatedKeys = statement.getGeneratedKeys()) {
                if (generatedKeys.next()) {
                    tx.setId(generatedKeys.getLong(1));
                }
            }
        } finally {
            releaseConnection(connection);
        }

        return tx;
    }

    public List<Double> findTop3ApprovedAmountsByUserId(String userId) throws SQLException {
        String sql = """
                SELECT amount FROM transactions
                WHERE user_id = ? AND decision = 'APPROVED'
                ORDER BY amount DESC
                LIMIT 3
                """;

        List<Double> amounts = new ArrayList<>();
        Connection connection = getConnection();

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, userId);

            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    amounts.add(rs.getDouble("amount"));
                }
            }
        } finally {
            releaseConnection(connection);
        }

        return amounts;
    }

    public Double findAverageAmountByUserId(String userId) throws SQLException {
        String sql = "SELECT COALESCE(AVG(amount), 0.0) as avg_amt FROM transactions WHERE user_id = ? AND decision = 'APPROVED'";

        Connection connection = getConnection();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, userId);

            try (ResultSet rs = statement.executeQuery()) {
                if (rs.next()) {
                    return rs.getDouble("avg_amt");
                }
            }
        } finally {
            releaseConnection(connection);
        }

        return 0.0;
    }

    public Long countApprovedByUserId(String userId) throws SQLException {
        String sql = "SELECT COUNT(*) as cnt FROM transactions WHERE user_id = ? AND decision = 'APPROVED'";

        Connection connection = getConnection();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, userId);

            try (ResultSet rs = statement.executeQuery()) {
                if (rs.next()) {
                    return rs.getLong("cnt");
                }
            }
        } finally {
            releaseConnection(connection);
        }

        return 0L;
    }

    public Long countByUserId(String userId) throws SQLException {
        String sql = "SELECT COUNT(*) as cnt FROM transactions WHERE user_id = ?";

        Connection connection = getConnection();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, userId);

            try (ResultSet rs = statement.executeQuery()) {
                if (rs.next()) {
                    return rs.getLong("cnt");
                }
            }
        } finally {
            releaseConnection(connection);
        }

        return 0L;
    }

    public List<String> findDistinctDeviceIdsByUserId(String userId) throws SQLException {
        String sql = "SELECT DISTINCT device_id FROM transactions WHERE user_id = ? AND device_id IS NOT NULL";

        List<String> devices = new ArrayList<>();
        Connection connection = getConnection();

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, userId);

            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    devices.add(rs.getString("device_id"));
                }
            }
        } finally {
            releaseConnection(connection);
        }

        return devices;
    }

    public List<String> findDistinctCountriesByUserId(String userId) throws SQLException {
        String sql = "SELECT DISTINCT country FROM transactions WHERE user_id = ? AND country IS NOT NULL";

        List<String> countries = new ArrayList<>();
        Connection connection = getConnection();

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, userId);

            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    countries.add(rs.getString("country"));
                }
            }
        } finally {
            releaseConnection(connection);
        }

        return countries;
    }
}
