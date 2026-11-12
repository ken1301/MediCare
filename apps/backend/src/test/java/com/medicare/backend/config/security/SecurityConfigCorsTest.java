package com.medicare.backend.config.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.medicare.backend.core.observability.RequestCorrelationFilter;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.cors.CorsConfiguration;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class SecurityConfigCorsTest {

    @Test
    void corsAllowsOnlyTheRequiredIdempotencyAndCorrelationHeadersInAdditionToExistingHeaders() {
        SecurityConfig securityConfig = new SecurityConfig(
                mock(RequestCorrelationFilter.class),
                mock(JwtAuthFilter.class),
                mock(MetricsScrapeAuthenticationFilter.class),
                mock(UserDetailsService.class),
                new ObjectMapper());
        ReflectionTestUtils.setField(securityConfig, "allowedOrigins", "https://client.example.test");

        CorsConfiguration cors = securityConfig.corsConfigurationSource()
                .getCorsConfiguration(new MockHttpServletRequest("OPTIONS", "/chat/consents"));

        assertTrue(cors.getAllowedHeaders().stream().anyMatch(header ->
                "X-Idempotency-Key".equalsIgnoreCase(header)));
        assertTrue(cors.getAllowedHeaders().stream().anyMatch(header ->
                "X-Correlation-Id".equalsIgnoreCase(header)));
        assertTrue(cors.getAllowedMethods().contains("OPTIONS"));
    }
}
