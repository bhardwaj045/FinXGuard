package com.finxguard.backend.servlet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.finxguard.backend.dao.TransactionJdbcDao;
import com.finxguard.backend.model.Transaction;

@SpringBootTest
@Transactional
class AuditReportServletTest {

    @Autowired
    private TransactionJdbcDao transactionJdbcDao;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void doGetReturnsJsonAndHtmlAuditReportsFromJdbc() throws Exception {
        Transaction flaggedTx = new Transaction();
        flaggedTx.setTransactionId("tx_servlet_001");
        flaggedTx.setUserId("user_servlet_1");
        flaggedTx.setAmount(42000.00);
        flaggedTx.setCurrency("INR");
        flaggedTx.setTransactionTime(LocalDateTime.now());
        flaggedTx.setRiskScore(88);
        flaggedTx.setStatus("COMPLETED");
        flaggedTx.setDecision("BLOCKED");
        transactionJdbcDao.insertTransaction(flaggedTx);

        Transaction nullDecisionTx = new Transaction();
        nullDecisionTx.setTransactionId("tx_servlet_null_002");
        nullDecisionTx.setUserId("user_servlet_2");
        nullDecisionTx.setAmount(1500.00);
        nullDecisionTx.setCurrency("INR");
        nullDecisionTx.setTransactionTime(LocalDateTime.now());
        nullDecisionTx.setRiskScore(60);
        nullDecisionTx.setStatus("PENDING");
        nullDecisionTx.setDecision(null);
        transactionJdbcDao.insertTransaction(nullDecisionTx);

        AuditReportServlet servlet = new AuditReportServlet(transactionJdbcDao, objectMapper);

        // JSON response check
        MockHttpServletRequest jsonReq = new MockHttpServletRequest("GET", "/api/admin/servlet/audit-report");
        MockHttpServletResponse jsonResp = new MockHttpServletResponse();
        servlet.doGet(jsonReq, jsonResp);

        assertEquals(200, jsonResp.getStatus());
        assertTrue(jsonResp.getContentType().contains("application/json"));
        String jsonBody = jsonResp.getContentAsString();
        assertTrue(jsonBody.contains("\"servlet\":\"AuditReportServlet\""));
        assertTrue(jsonBody.contains("tx_servlet_001"));

        // HTML response check
        MockHttpServletRequest htmlReq = new MockHttpServletRequest("GET", "/api/admin/servlet/audit-report");
        htmlReq.setParameter("format", "html");
        MockHttpServletResponse htmlResp = new MockHttpServletResponse();
        servlet.doGet(htmlReq, htmlResp);

        assertEquals(200, htmlResp.getStatus());
        assertTrue(htmlResp.getContentType().contains("text/html"));
        assertTrue(htmlResp.getContentAsString().contains("FinXGuard JDBC Audit Report"));
    }
}
