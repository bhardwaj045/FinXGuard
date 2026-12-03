package com.finxguard.backend.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.finxguard.backend.auth.AuthContext;
import com.finxguard.backend.auth.AuthService;
import com.finxguard.backend.auth.AuthenticatedUser;
import com.finxguard.backend.auth.SessionAuthenticationFilter;
import com.finxguard.backend.auth.SupabaseTokenVerifier;
import com.finxguard.backend.dao.SystemConfigJdbcDao;
import com.finxguard.backend.model.SystemConfig;

@SpringBootTest
@TestPropertySource(properties = "finxguard.service.internal-key=test-internal-service-secret-2026")
class ConfigControllerAuthorizationTest {

    @Autowired
    private ConfigController configController;

    @Autowired
    private SystemConfigJdbcDao systemConfigJdbcDao;

    @Autowired
    private SessionAuthenticationFilter authenticationFilter;

    @Autowired
    private AuthService authService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private SupabaseTokenVerifier tokenVerifier;

    @BeforeEach
    void resetDatabase() throws Exception {
        jdbcTemplate.update("DELETE FROM app_users");
        systemConfigJdbcDao.updateConfig(new SystemConfig(0.90, 15.0, 3, 5, 60), "system");
    }

    @Test
    void nonAdminCannotModifyConfigurationThroughFilterOrController() throws Exception {
        String userToken = "valid-user-token";
        SupabaseTokenVerifier.SupabaseUser sbUser = new SupabaseTokenVerifier.SupabaseUser(
                "sb-user-cfg", "user.cfg@example.com", "Standard User", "USER");
        when(tokenVerifier.verify(userToken)).thenReturn(sbUser);
        AuthenticatedUser syncedUser = authService.synchronizeSupabaseProfile(sbUser, "Standard User");

        MockHttpServletRequest filterReq = new MockHttpServletRequest("PUT", "/api/admin/configuration");
        filterReq.addHeader("Authorization", "Bearer " + userToken);
        MockHttpServletResponse filterResp = new MockHttpServletResponse();
        authenticationFilter.doFilter(filterReq, filterResp, new MockFilterChain());
        assertEquals(HttpStatus.FORBIDDEN.value(), filterResp.getStatus());

        MockHttpServletRequest directReq = new MockHttpServletRequest("PUT", "/api/admin/configuration");
        directReq.setAttribute(AuthContext.REQUEST_ATTRIBUTE, syncedUser);
        ResponseEntity<?> directResp = configController.updateConfig(
                new SystemConfig(0.75, 10.0, 2, 4, 45), directReq);
        assertEquals(HttpStatus.FORBIDDEN, directResp.getStatusCode());

        // Persisted configuration remains unchanged
        SystemConfig current = systemConfigJdbcDao.getConfig();
        assertEquals(0.90, current.getMlFraudThreshold());
        assertEquals(15.0, current.getAmountAnomalyMultiplier());
        assertEquals(3, current.getMinUserHistory());
        assertEquals(5, current.getVelocityThreshold());
        assertEquals(60, current.getVelocityWindow());
    }

    @Test
    void adminCanPersistValidConfigurationAndRejectsInvalidValues() throws Exception {
        AuthenticatedUser admin = new AuthenticatedUser(
                "admin-id-1", "Admin User", "admin@finxguard.com", "ADMIN", java.time.LocalDateTime.now());
        MockHttpServletRequest request = new MockHttpServletRequest("PUT", "/api/admin/configuration");
        request.setAttribute(AuthContext.REQUEST_ATTRIBUTE, admin);

        ResponseEntity<?> invalidResp = configController.updateConfig(
                new SystemConfig(1.50, 15.0, 3, 5, 60), request);
        assertEquals(HttpStatus.BAD_REQUEST, invalidResp.getStatusCode());
        assertEquals(0.90, systemConfigJdbcDao.getConfig().getMlFraudThreshold());

        ResponseEntity<?> validResp = configController.updateConfig(
                new SystemConfig(0.82, 12.0, 4, 7, 90), request);
        assertEquals(HttpStatus.OK, validResp.getStatusCode());

        SystemConfig saved = systemConfigJdbcDao.getConfig();
        assertEquals(0.82, saved.getMlFraudThreshold());
        assertEquals(12.0, saved.getAmountAnomalyMultiplier());
        assertEquals(4, saved.getMinUserHistory());
        assertEquals(7, saved.getVelocityThreshold());
        assertEquals(90, saved.getVelocityWindow());
        assertEquals("admin@finxguard.com", saved.getUpdatedBy());
    }
}
