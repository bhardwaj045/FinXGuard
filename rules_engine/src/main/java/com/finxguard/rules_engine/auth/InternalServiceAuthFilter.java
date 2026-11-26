package com.finxguard.rules_engine.auth;

import java.io.IOException;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Component
public class InternalServiceAuthFilter extends OncePerRequestFilter {

    public static final String INTERNAL_KEY_HEADER = "X-Internal-Service-Key";

    private final String internalServiceKey;

    public InternalServiceAuthFilter(
            @Value("${finxguard.service.internal-key:}") String internalServiceKey) {
        this.internalServiceKey = internalServiceKey;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain)
            throws ServletException, IOException {

        String path = request.getRequestURI();

        // Allow Actuator and public health/metrics checks without internal key
        if (path.startsWith("/actuator") || "OPTIONS".equalsIgnoreCase(request.getMethod())) {
            filterChain.doFilter(request, response);
            return;
        }

        // Enforce internal service key on service APIs if configured
        if (internalServiceKey != null && !internalServiceKey.isBlank()) {
            String providedKey = request.getHeader(INTERNAL_KEY_HEADER);
            if (providedKey == null || !internalServiceKey.equals(providedKey)) {
                response.sendError(HttpStatus.UNAUTHORIZED.value(), "Invalid or missing X-Internal-Service-Key");
                return;
            }
        }

        filterChain.doFilter(request, response);
    }
}
