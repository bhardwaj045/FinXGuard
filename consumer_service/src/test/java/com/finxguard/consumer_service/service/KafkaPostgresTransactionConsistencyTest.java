package com.finxguard.consumer_service.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.DefaultTransactionDefinition;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.finxguard.consumer_service.client.RuleEngineClient;
import com.finxguard.consumer_service.dao.TransactionJdbcDao;
import com.finxguard.consumer_service.model.RuleResult;
import com.finxguard.consumer_service.model.Transaction;
import com.finxguard.consumer_service.model.TransactionEvent;

@SpringBootTest
public class KafkaPostgresTransactionConsistencyTest {

    @Autowired
    private KafkaConsumerService kafkaConsumerService;

    @Autowired
    private TransactionJdbcDao transactionJdbcDao;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private RuleEngineClient ruleEngineClient;

    @BeforeEach
    void setupDatabase() {
        jdbcTemplate.update("DELETE FROM transactions");
        when(ruleEngineClient.evaluateRules(any())).thenReturn(
                new RuleResult(false, 0, List.of())
        );
    }

    @Test
    void testHappyPath_ConsistentKafkaConsumptionAndPostgresPersistence() throws Exception {
        String txId = "tx_consist_001";
        TransactionEvent event = new TransactionEvent();
        event.setTransactionId(txId);
        event.setUserId("user_consist_1");
        event.setAmount(450.0);
        event.setCurrency("INR");
        event.setCountry("IN");
        event.setDeviceId("dev_c_1");
        event.setMerchantId("m_001");
        event.setMerchantCategory("RETAIL");
        event.setChannel("WEB");
        event.setTransactionTime(LocalDateTime.now());

        String json = objectMapper.writeValueAsString(event);

        // Process Kafka message
        kafkaConsumerService.consumeTransaction(json);

        // Verify Direct JDBC sees the record consistently in PostgreSQL
        assertTrue(transactionJdbcDao.existsByTransactionId(txId));

        Long userCount = transactionJdbcDao.countByUserId("user_consist_1");
        assertEquals(1L, userCount);

        Double avg = transactionJdbcDao.findAverageAmountByUserId("user_consist_1");
        assertEquals(450.0, avg, 0.001);
    }

    @Test
    void testIdempotency_DuplicateKafkaMessageDoesNotDuplicatePostgresRecords() throws Exception {
        String txId = "tx_idempotent_001";
        TransactionEvent event = new TransactionEvent();
        event.setTransactionId(txId);
        event.setUserId("user_idem_1");
        event.setAmount(1200.0);
        event.setCurrency("INR");
        event.setCountry("IN");
        event.setDeviceId("dev_i_1");
        event.setMerchantId("m_002");
        event.setMerchantCategory("RETAIL");
        event.setChannel("WEB");
        event.setTransactionTime(LocalDateTime.now());

        String json = objectMapper.writeValueAsString(event);

        // First delivery: initial commit
        kafkaConsumerService.consumeTransaction(json);
        assertTrue(transactionJdbcDao.existsByTransactionId(txId));

        Long countAfterFirst = transactionJdbcDao.countByUserId("user_idem_1");
        assertEquals(1L, countAfterFirst);

        // Second delivery (simulating Kafka at-least-once redelivery or consumer rebalance)
        kafkaConsumerService.consumeTransaction(json);

        // Record count must remain exactly 1 (no duplicate rows)
        Long countAfterSecond = transactionJdbcDao.countByUserId("user_idem_1");
        assertEquals(1L, countAfterSecond);
    }

    @Test
    void testDistributedRollbackConsistency_FailureRollsBackPostgresState() {
        String txId = "tx_fail_001";
        TransactionEvent event = new TransactionEvent();
        event.setTransactionId(txId);
        event.setUserId("user_fail_1");
        event.setAmount(800.0);

        // Simulate rules engine failure throwing exception
        when(ruleEngineClient.evaluateRules(any())).thenThrow(new RuntimeException("Rules Engine RPC Failure"));

        assertThrows(RuntimeException.class, () -> {
            String json = objectMapper.writeValueAsString(event);
            kafkaConsumerService.consumeTransaction(json);
        });

        // Verify that failed processing leaves NO dirty rows in PostgreSQL
        try {
            assertFalse(transactionJdbcDao.existsByTransactionId(txId), "Rolled back transaction must not persist in DB");
            assertEquals(0L, transactionJdbcDao.countByUserId("user_fail_1"));
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    @Test
    void testDirectJdbcTransactionIsolationAndRollback() throws Exception {
        DefaultTransactionDefinition def = new DefaultTransactionDefinition();
        def.setName("ManualConsistencyTestTx");
        TransactionStatus status = transactionManager.getTransaction(def);

        Transaction tx = new Transaction();
        tx.setTransactionId("tx_manual_rollback_01");
        tx.setUserId("user_manual_1");
        tx.setAmount(2500.0);
        tx.setDecision("APPROVED");
        tx.setStatus("APPROVED");

        transactionJdbcDao.saveTransaction(tx);
        assertTrue(transactionJdbcDao.existsByTransactionId("tx_manual_rollback_01"));

        // Roll back the transaction explicitly
        transactionManager.rollback(status);

        // Verify direct JDBC confirms rollback
        assertFalse(transactionJdbcDao.existsByTransactionId("tx_manual_rollback_01"),
                "Direct JDBC transaction rollback must remove uncommitted rows");
    }

    @Test
    void testDirectJdbcAggregatesMatchBehavioralProfiles() throws Exception {
        Transaction tx1 = new Transaction();
        tx1.setTransactionId("tx_agg_1");
        tx1.setUserId("user_agg_test");
        tx1.setAmount(100.0);
        tx1.setDecision("APPROVED");
        tx1.setDeviceId("dev_1");
        tx1.setCountry("IN");

        Transaction tx2 = new Transaction();
        tx2.setTransactionId("tx_agg_2");
        tx2.setUserId("user_agg_test");
        tx2.setAmount(300.0);
        tx2.setDecision("APPROVED");
        tx2.setDeviceId("dev_2");
        tx2.setCountry("US");

        Transaction tx3 = new Transaction();
        tx3.setTransactionId("tx_agg_3");
        tx3.setUserId("user_agg_test");
        tx3.setAmount(500.0);
        tx3.setDecision("BLOCKED");
        tx3.setDeviceId("dev_3");
        tx3.setCountry("RU");

        transactionJdbcDao.saveTransaction(tx1);
        transactionJdbcDao.saveTransaction(tx2);
        transactionJdbcDao.saveTransaction(tx3);

        assertEquals(3L, transactionJdbcDao.countByUserId("user_agg_test"));
        assertEquals(2L, transactionJdbcDao.countApprovedByUserId("user_agg_test"));
        assertEquals(200.0, transactionJdbcDao.findAverageAmountByUserId("user_agg_test"), 0.001);

        List<Double> topAmounts = transactionJdbcDao.findTop3ApprovedAmountsByUserId("user_agg_test");
        assertEquals(2, topAmounts.size());
        assertEquals(300.0, topAmounts.get(0));
        assertEquals(100.0, topAmounts.get(1));

        List<String> devices = transactionJdbcDao.findDistinctDeviceIdsByUserId("user_agg_test");
        assertEquals(3, devices.size());

        List<String> countries = transactionJdbcDao.findDistinctCountriesByUserId("user_agg_test");
        assertEquals(3, countries.size());
    }
}
