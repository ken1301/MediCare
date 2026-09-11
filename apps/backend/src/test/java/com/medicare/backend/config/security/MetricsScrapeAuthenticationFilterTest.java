package com.medicare.backend.config.security;

import jakarta.servlet.ServletException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MetricsScrapeAuthenticationFilterTest {

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void fileBackedTokenAuthenticatesMetricsRequest() throws Exception {
        Path tokenFile = Files.createTempFile("medicare-metrics-token", ".secret");
        Files.writeString(tokenFile, "file-token\n");

        MetricsScrapeAuthenticationFilter filter = new MetricsScrapeAuthenticationFilter("", tokenFile.toString());
        MockHttpServletRequest request = metricsRequest("file-token");
        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        assertNotNull(SecurityContextHolder.getContext().getAuthentication());
        assertEquals("metrics-scraper", SecurityContextHolder.getContext().getAuthentication().getName());
        Files.deleteIfExists(tokenFile);
    }

    @Test
    void mismatchedInlineAndFileTokensFailFast() throws IOException {
        Path tokenFile = Files.createTempFile("medicare-metrics-token", ".secret");
        Files.writeString(tokenFile, "file-token");

        assertThrows(IllegalStateException.class,
                () -> new MetricsScrapeAuthenticationFilter("inline-token", tokenFile.toString()));
        Files.deleteIfExists(tokenFile);
    }

    @Test
    void missingFileKeepsInlineTokenCompatibility() throws ServletException, IOException {
        MetricsScrapeAuthenticationFilter filter = new MetricsScrapeAuthenticationFilter(
                "inline-token", "C:/path/that/does/not/exist/metrics-token"
        );
        filter.doFilter(metricsRequest("inline-token"), new MockHttpServletResponse(), new MockFilterChain());

        assertEquals("metrics-scraper", SecurityContextHolder.getContext().getAuthentication().getName());
    }

    private MockHttpServletRequest metricsRequest(String token) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/actuator/prometheus");
        request.addHeader("Authorization", "Bearer " + token);
        return request;
    }
}
