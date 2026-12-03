package com.finxguard.backend.controller;

import java.sql.SQLException;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.finxguard.backend.auth.AuthContext;
import com.finxguard.backend.auth.AuthenticatedUser;
import com.finxguard.backend.dao.SystemConfigJdbcDao;
import com.finxguard.backend.model.SystemConfig;

import jakarta.servlet.http.HttpServletRequest;

@RestController
@RequestMapping("/api/admin/configuration")
@CrossOrigin(origins = {"http://localhost:5173", "http://127.0.0.1:5173", "http://localhost:3000", "http://localhost:3001", "http://127.0.0.1:3000", "http://127.0.0.1:3001"})
public class ConfigController {

    private final SystemConfigJdbcDao systemConfigJdbcDao;

    public ConfigController(SystemConfigJdbcDao systemConfigJdbcDao) {
        this.systemConfigJdbcDao = systemConfigJdbcDao;
    }

    @GetMapping
    public ResponseEntity<?> getConfig() {
        try {
            return ResponseEntity.ok(systemConfigJdbcDao.getConfig());
        } catch (SQLException ex) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("message", "Unable to load fraud configuration."));
        }
    }

    @PutMapping
    public ResponseEntity<?> updateConfig(
            @RequestBody(required = false) SystemConfig requestBody,
            HttpServletRequest request) {
        Object rawPrincipal = request.getAttribute(AuthContext.REQUEST_ATTRIBUTE);
        AuthenticatedUser principal = rawPrincipal instanceof AuthenticatedUser user ? user : null;
        if (principal == null || !"ADMIN".equalsIgnoreCase(principal.role())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("message", "Administrator permission is required to modify configuration."));
        }

        if (requestBody == null) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", "Configuration payload is required."));
        }

        String validationError = validateConfig(requestBody);
        if (validationError != null) {
            return ResponseEntity.badRequest().body(Map.of("message", validationError));
        }

        try {
            SystemConfig saved = systemConfigJdbcDao.updateConfig(requestBody, principal.email());
            return ResponseEntity.ok(saved);
        } catch (SQLException ex) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("message", "Failed to save fraud configuration."));
        }
    }

    private static String validateConfig(SystemConfig config) {
        if (Double.isNaN(config.getMlFraudThreshold())
                || config.getMlFraudThreshold() <= 0.0
                || config.getMlFraudThreshold() > 1.0) {
            return "ML Fraud Threshold must be between 0.01 and 1.00.";
        }
        if (Double.isNaN(config.getAmountAnomalyMultiplier())
                || config.getAmountAnomalyMultiplier() < 1.0
                || config.getAmountAnomalyMultiplier() > 1000.0) {
            return "Amount Anomaly Multiplier must be between 1 and 1000.";
        }
        if (config.getMinUserHistory() < 1 || config.getMinUserHistory() > 100) {
            return "Minimum Transaction History must be between 1 and 100.";
        }
        if (config.getVelocityThreshold() < 1 || config.getVelocityThreshold() > 1000) {
            return "Velocity Transaction Limit must be between 1 and 1000.";
        }
        if (config.getVelocityWindow() < 10 || config.getVelocityWindow() > 86400) {
            return "Velocity Time Window must be between 10 and 86400 seconds.";
        }
        return null;
    }
}
