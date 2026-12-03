package com.finxguard.backend.servlet;

import java.io.IOException;
import java.io.PrintWriter;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.boot.web.servlet.ServletRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.finxguard.backend.dao.TransactionJdbcDao;
import com.finxguard.backend.model.Transaction;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Direct Jakarta HttpServlet implementation exposing a real-time JDBC-backed
 * audit ledger summary and suspicious transaction report under /api/admin/servlet/audit-report.
 * Protected by SessionAuthenticationFilter (ADMIN role required).
 */
public class AuditReportServlet extends HttpServlet {

    private final transient TransactionJdbcDao transactionJdbcDao;
    private final transient ObjectMapper objectMapper;

    public AuditReportServlet(TransactionJdbcDao transactionJdbcDao, ObjectMapper objectMapper) {
        this.transactionJdbcDao = transactionJdbcDao;
        this.objectMapper = objectMapper != null ? objectMapper : new ObjectMapper();
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {

        String format = req.getParameter("format");

        try {
            Map<String, Long> rawCounts = transactionJdbcDao.countByDecision();
            Map<String, Long> decisionCounts = new LinkedHashMap<>();
            rawCounts.forEach((k, v) ->
                    decisionCounts.merge(k != null ? k : "UNPROCESSED", v != null ? v : 0L, Long::sum));

            List<Transaction> suspicious = transactionJdbcDao.findSuspicious(10);
            long totalCount = decisionCounts.values().stream().mapToLong(Long::longValue).sum();

            if ("html".equalsIgnoreCase(format)) {
                resp.setStatus(HttpServletResponse.SC_OK);
                resp.setContentType("text/html; charset=UTF-8");
                writeHtmlReport(resp.getWriter(), totalCount, decisionCounts, suspicious);
                return;
            }

            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("servlet", "AuditReportServlet");
            payload.put("totalTransactions", totalCount);
            payload.put("decisionBreakdown", decisionCounts);
            payload.put("suspiciousCount", suspicious.size());
            payload.put("recentSuspicious", suspicious.stream().limit(10).map(tx -> {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("transactionId", tx.getTransactionId());
                item.put("userId", tx.getUserId());
                item.put("amount", tx.getAmount() != null ? tx.getAmount() : 0.0);
                item.put("currency", tx.getCurrency() != null ? tx.getCurrency() : "INR");
                item.put("riskScore", tx.getRiskScore() != null ? tx.getRiskScore() : 0);
                item.put("decision", tx.getDecision() != null ? tx.getDecision() : "UNPROCESSED");
                return item;
            }).toList());

            resp.setStatus(HttpServletResponse.SC_OK);
            resp.setContentType("application/json; charset=UTF-8");
            resp.getWriter().write(objectMapper.writeValueAsString(payload));
        } catch (SQLException ex) {
            resp.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            resp.setContentType("application/json; charset=UTF-8");
            resp.getWriter().write("{\"error\":\"Failed to generate JDBC servlet audit report\"}");
        }
    }

    private static void writeHtmlReport(
            PrintWriter out,
            long totalCount,
            Map<String, Long> decisionCounts,
            List<Transaction> suspicious) {

        out.println("<!DOCTYPE html><html lang='en'><head><meta charset='UTF-8'>");
        out.println("<title>FinXGuard Servlet Audit Report</title></head><body>");
        out.println("<h1>FinXGuard JDBC Audit Report</h1>");
        out.printf("<p>Total Transactions: <strong>%d</strong></p>%n", totalCount);
        out.println("<ul>");
        decisionCounts.forEach((decision, count) ->
                out.printf("<li>%s: %d</li>%n", escapeHtml(decision), count));
        out.println("</ul>");
        out.printf("<p>Flagged / Suspicious Cases: <strong>%d</strong></p>%n", suspicious.size());
        out.println("</body></html>");
    }

    private static String escapeHtml(String value) {
        if (value == null) return "";
        return value.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;");
    }

    @Configuration
    public static class ServletConfig {
        @Bean
        public ServletRegistrationBean<AuditReportServlet> auditReportServletRegistration(
                TransactionJdbcDao transactionJdbcDao,
                ObjectMapper objectMapper) {
            return new ServletRegistrationBean<>(
                    new AuditReportServlet(transactionJdbcDao, objectMapper),
                    "/api/admin/servlet/audit-report");
        }
    }
}
