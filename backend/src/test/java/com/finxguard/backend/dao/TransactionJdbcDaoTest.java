package com.finxguard.backend.dao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import com.finxguard.backend.model.Transaction;

@SpringBootTest
class TransactionJdbcDaoTest {

    @Autowired
    private TransactionJdbcDao transactionJdbcDao;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setup() {
        jdbcTemplate.update("DELETE FROM transactions");
    }

    private Transaction buildTestTransaction(String txId, String userId, double amount, String decision, int riskScore) {
        Transaction tx = new Transaction();
        tx.setTransactionId(txId);
        tx.setUserId(userId);
        tx.setCardId("card_" + userId);
        tx.setAmount(amount);
        tx.setCurrency("INR");
        tx.setMerchantId("merchant_test");
        tx.setMerchantCategory("RETAIL");
        tx.setCountry("IN");
        tx.setCity("Mumbai");
        tx.setDeviceId("device_test_1");
        tx.setIpAddress("127.0.0.1");
        tx.setChannel("WEB");
        tx.setTransactionTime(LocalDateTime.now());
        tx.setFraudProbability(decision.equals("BLOCKED") ? 0.95 : 0.05);
        tx.setRuleFlag(decision.equals("BLOCKED"));
        tx.setRuleScore(decision.equals("BLOCKED") ? 60 : 0);
        tx.setRiskScore(riskScore);
        tx.setStatus(decision);
        tx.setDecision(decision);
        tx.setDecisionReasons("TEST_EVALUATION");
        tx.setModelVersion("v1");
        tx.setProcessedAt(LocalDateTime.now());
        tx.setCreatedAt(LocalDateTime.now());
        return tx;
    }

    @Test
    @Transactional
    void testDirectJdbcInsertAndFind() throws Exception {
        String txId = "tx_jdbc_" + UUID.randomUUID();
        Transaction tx = buildTestTransaction(txId, "user_jdbc_1", 1500.0, "APPROVED", 10);

        Transaction inserted = transactionJdbcDao.insertTransaction(tx);
        assertNotNull(inserted.getId(), "Generated ID must not be null");

        assertTrue(transactionJdbcDao.existsByTransactionId(txId));

        Optional<Transaction> fetched = transactionJdbcDao.findByTransactionId(txId);
        assertTrue(fetched.isPresent());
        assertEquals("user_jdbc_1", fetched.get().getUserId());
        assertEquals(1500.0, fetched.get().getAmount(), 0.001);
        assertEquals("APPROVED", fetched.get().getDecision());
    }

    @Test
    @Transactional
    void testBatchInsertAndAggregates() throws Exception {
        Transaction tx1 = buildTestTransaction("tx_batch_1", "user_batch", 200.0, "APPROVED", 15);
        Transaction tx2 = buildTestTransaction("tx_batch_2", "user_batch", 8000.0, "BLOCKED", 85);
        Transaction tx3 = buildTestTransaction("tx_batch_3", "user_batch", 3500.0, "REVIEW", 55);

        int[] batchResult = transactionJdbcDao.batchInsertTransactions(List.of(tx1, tx2, tx3));
        assertEquals(3, batchResult.length);

        List<Transaction> userTxs = transactionJdbcDao.findByUserId("user_batch", 10);
        assertEquals(3, userTxs.size());

        List<Transaction> suspicious = transactionJdbcDao.findSuspicious(10);
        assertEquals(2, suspicious.size());

        Map<String, Long> counts = transactionJdbcDao.countByDecision();
        assertEquals(1L, counts.get("APPROVED"));
        assertEquals(1L, counts.get("BLOCKED"));
        assertEquals(1L, counts.get("REVIEW"));
    }

    @Test
    @Transactional
    void testUpdateDecisionAndDelete() throws Exception {
        String txId = "tx_upd_" + UUID.randomUUID();
        Transaction tx = buildTestTransaction(txId, "user_upd", 900.0, "REVIEW", 50);
        transactionJdbcDao.insertTransaction(tx);

        boolean updated = transactionJdbcDao.updateDecision(txId, "BLOCKED", "ANALYST_OVERRIDE", 90);
        assertTrue(updated);

        Optional<Transaction> fetched = transactionJdbcDao.findByTransactionId(txId);
        assertTrue(fetched.isPresent());
        assertEquals("BLOCKED", fetched.get().getDecision());
        assertEquals("ANALYST_OVERRIDE", fetched.get().getDecisionReasons());
        assertEquals(90, fetched.get().getRiskScore());

        boolean deleted = transactionJdbcDao.deleteByTransactionId(txId);
        assertTrue(deleted);
        assertFalse(transactionJdbcDao.existsByTransactionId(txId));
    }
}
