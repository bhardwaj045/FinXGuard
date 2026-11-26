package com.finxguard.rules_engine.auth;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.TestPropertySource;
import org.springframework.web.client.RestClient;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestPropertySource(properties = {
        "finxguard.service.internal-key=SECURE-SECRET-KEY-2026-TEST",
        "spring.data.redis.host=localhost",
        "spring.data.redis.port=6379",
        "management.endpoints.web.exposure.include=health,info,metrics,prometheus",
        "management.health.redis.enabled=false"
})
public class InternalServiceAuthAndMonitoringTest {

    @LocalServerPort
    private int port;

    @Test
    void testActuatorHealthIsPubliclyAccessible() {
        RestClient client = RestClient.builder().baseUrl("http://localhost:" + port).build();
        ResponseEntity<String> response = client.get()
                .uri("/actuator/health")
                .retrieve()
                .toEntity(String.class);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertTrue(response.getBody().contains("UP"));
    }

    @Test
    void testActuatorPrometheusIsPubliclyAccessible() {
        RestClient client = RestClient.builder().baseUrl("http://localhost:" + port).build();
        ResponseEntity<String> response = client.get()
                .uri("/actuator/prometheus")
                .retrieve()
                .toEntity(String.class);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertTrue(response.getBody().contains("jvm_memory") || response.getBody().contains("process_uptime"));
    }

    @Test
    void testServiceEndpointRejectsMissingInternalKey() {
        RestClient client = RestClient.builder().baseUrl("http://localhost:" + port).build();
        try {
            client.post()
                    .uri("/api/rules/velocity/user-123")
                    .retrieve()
                    .toBodilessEntity();
            fail("Expected 401 Unauthorized when missing X-Internal-Service-Key");
        } catch (org.springframework.web.client.HttpClientErrorException ex) {
            assertEquals(HttpStatus.UNAUTHORIZED, ex.getStatusCode());
        }
    }

    @Test
    void testServiceEndpointRejectsInvalidInternalKey() {
        RestClient client = RestClient.builder().baseUrl("http://localhost:" + port).build();
        try {
            client.post()
                    .uri("/api/rules/velocity/user-123")
                    .header("X-Internal-Service-Key", "WRONG-KEY")
                    .retrieve()
                    .toBodilessEntity();
            fail("Expected 401 Unauthorized when providing invalid X-Internal-Service-Key");
        } catch (org.springframework.web.client.HttpClientErrorException ex) {
            assertEquals(HttpStatus.UNAUTHORIZED, ex.getStatusCode());
        }
    }

    @Test
    void testServiceEndpointAcceptsValidInternalKey() {
        RestClient client = RestClient.builder().baseUrl("http://localhost:" + port).build();
        // Since Redis is not running, we test that authentication passes (not 401)
        try {
            client.post()
                    .uri("/api/rules/velocity/user-123")
                    .header("X-Internal-Service-Key", "SECURE-SECRET-KEY-2026-TEST")
                    .retrieve()
                    .toEntity(String.class);
        } catch (org.springframework.web.client.HttpClientErrorException ex) {
            assertNotEquals(HttpStatus.UNAUTHORIZED, ex.getStatusCode());
            assertNotEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
        } catch (Exception ignored) {
            // Redis connection failure down the line is expected in unit test without mock/embedded redis
        }
    }
}
