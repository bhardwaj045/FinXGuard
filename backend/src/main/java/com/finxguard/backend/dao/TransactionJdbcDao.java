package com.finxguard.backend.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import javax.sql.DataSource;

import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.stereotype.Repository;

import com.finxguard.backend.model.Transaction;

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

    public List<String> findTransactionIdsByUser(String userId) throws Exception {
        String sql = """
                SELECT transaction_id
                FROM transactions
                WHERE user_id = ?
                ORDER BY id DESC
                """;

        List<String> transactionIds = new ArrayList<>();
        Connection connection = getConnection();

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, userId);

            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    transactionIds.add(resultSet.getString("transaction_id"));
                }
            }
        } finally {
            releaseConnection(connection);
        }

        return transactionIds;
    }

    public Transaction insertTransaction(Transaction tx) throws SQLException {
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
            bindTransactionParameters(statement, tx);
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

    public int[] batchInsertTransactions(List<Transaction> transactions) throws SQLException {
        if (transactions == null || transactions.isEmpty()) {
            return new int[0];
        }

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
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            for (Transaction tx : transactions) {
                bindTransactionParameters(statement, tx);
                statement.addBatch();
            }

            return statement.executeBatch();
        } finally {
            releaseConnection(connection);
        }
    }

    public Optional<Transaction> findByTransactionId(String transactionId) throws SQLException {
        String sql = "SELECT * FROM transactions WHERE transaction_id = ? LIMIT 1";

        Connection connection = getConnection();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, transactionId);

            try (ResultSet rs = statement.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapRowToTransaction(rs));
                }
            }
        } finally {
            releaseConnection(connection);
        }

        return Optional.empty();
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

    public List<Transaction> findByUserId(String userId, int limit) throws SQLException {
        String sql = """
                SELECT * FROM transactions
                WHERE user_id = ?
                ORDER BY transaction_time DESC
                LIMIT ?
                """;

        List<Transaction> transactions = new ArrayList<>();
        Connection connection = getConnection();

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, userId);
            statement.setInt(2, limit > 0 ? limit : 50);

            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    transactions.add(mapRowToTransaction(rs));
                }
            }
        } finally {
            releaseConnection(connection);
        }

        return transactions;
    }

    public List<Transaction> findAll(int limit, int offset) throws SQLException {
        String sql = """
                SELECT * FROM transactions
                ORDER BY transaction_time DESC
                LIMIT ? OFFSET ?
                """;

        List<Transaction> transactions = new ArrayList<>();
        Connection connection = getConnection();

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, limit > 0 ? limit : 100);
            statement.setInt(2, Math.max(0, offset));

            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    transactions.add(mapRowToTransaction(rs));
                }
            }
        } finally {
            releaseConnection(connection);
        }

        return transactions;
    }

    public List<Transaction> findSuspicious(int limit) throws SQLException {
        String sql = """
                SELECT * FROM transactions
                WHERE decision IN ('BLOCKED', 'REVIEW') OR risk_score >= 50
                ORDER BY transaction_time DESC
                LIMIT ?
                """;

        List<Transaction> transactions = new ArrayList<>();
        Connection connection = getConnection();

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, limit > 0 ? limit : 100);

            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    transactions.add(mapRowToTransaction(rs));
                }
            }
        } finally {
            releaseConnection(connection);
        }

        return transactions;
    }

    public boolean updateDecision(String transactionId, String decision, String reasons, int riskScore) throws SQLException {
        String sql = """
                UPDATE transactions
                SET decision = ?, status = ?, decision_reasons = ?, risk_score = ?
                WHERE transaction_id = ?
                """;

        Connection connection = getConnection();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, decision);
            statement.setString(2, decision);
            statement.setString(3, reasons);
            statement.setInt(4, riskScore);
            statement.setString(5, transactionId);

            return statement.executeUpdate() > 0;
        } finally {
            releaseConnection(connection);
        }
    }

    public Map<String, Long> countByDecision() throws SQLException {
        String sql = "SELECT decision, COUNT(*) as cnt FROM transactions GROUP BY decision";

        Map<String, Long> decisionCounts = new HashMap<>();
        Connection connection = getConnection();

        try (PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet rs = statement.executeQuery()) {

            while (rs.next()) {
                decisionCounts.put(rs.getString("decision"), rs.getLong("cnt"));
            }
        } finally {
            releaseConnection(connection);
        }

        return decisionCounts;
    }

    public boolean deleteByTransactionId(String transactionId) throws SQLException {
        String sql = "DELETE FROM transactions WHERE transaction_id = ?";

        Connection connection = getConnection();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, transactionId);
            return statement.executeUpdate() > 0;
        } finally {
            releaseConnection(connection);
        }
    }

    // -------------------------------------------------------------------------
    // Helper Mappings & Parameter Binding
    // -------------------------------------------------------------------------

    private void bindTransactionParameters(PreparedStatement statement, Transaction tx) throws SQLException {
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
    }

    private Transaction mapRowToTransaction(ResultSet rs) throws SQLException {
        Transaction tx = new Transaction();
        tx.setId(rs.getLong("id"));
        tx.setTransactionId(rs.getString("transaction_id"));
        tx.setUserId(rs.getString("user_id"));
        tx.setCardId(rs.getString("card_id"));
        tx.setAmount(rs.getDouble("amount"));
        tx.setCurrency(rs.getString("currency"));
        tx.setMerchantId(rs.getString("merchant_id"));
        tx.setMerchantCategory(rs.getString("merchant_category"));
        tx.setCountry(rs.getString("country"));
        tx.setCity(rs.getString("city"));
        tx.setDeviceId(rs.getString("device_id"));
        tx.setIpAddress(rs.getString("ip_address"));
        tx.setChannel(rs.getString("channel"));

        Timestamp txTime = rs.getTimestamp("transaction_time");
        if (txTime != null) {
            tx.setTransactionTime(txTime.toLocalDateTime());
        }

        double prob = rs.getDouble("fraud_probability");
        if (!rs.wasNull()) {
            tx.setFraudProbability(prob);
        }

        tx.setRuleFlag(rs.getBoolean("rule_flag"));
        tx.setRuleScore(rs.getInt("rule_score"));
        tx.setRiskScore(rs.getInt("risk_score"));
        tx.setStatus(rs.getString("status"));
        tx.setDecision(rs.getString("decision"));
        tx.setDecisionReasons(rs.getString("decision_reasons"));
        tx.setModelVersion(rs.getString("model_version"));

        Timestamp procAt = rs.getTimestamp("processed_at");
        if (procAt != null) {
            tx.setProcessedAt(procAt.toLocalDateTime());
        }

        Timestamp createAt = rs.getTimestamp("created_at");
        if (createAt != null) {
            tx.setCreatedAt(createAt.toLocalDateTime());
        }

        return tx;
    }
}
