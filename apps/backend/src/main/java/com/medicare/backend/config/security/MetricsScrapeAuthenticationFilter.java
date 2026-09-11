package com.medicare.backend.config.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.List;

/** Authenticates the internal metrics scraper without reusing a user JWT. */
@Component
public class MetricsScrapeAuthenticationFilter extends OncePerRequestFilter {

    private static final String PROMETHEUS_PATH = "/actuator/prometheus";
    private static final String BEARER_PREFIX = "Bearer ";

    private final String scrapeToken;

    public MetricsScrapeAuthenticationFilter(
            @Value("${app.metrics.scrape-token:}") String scrapeToken,
            @Value("${app.metrics.scrape-token-file:}") String scrapeTokenFile
    ) {
        String configuredToken = normalize(scrapeToken);
        String fileToken = readTokenFile(scrapeTokenFile);
        if (!configuredToken.isBlank() && !fileToken.isBlank()
                && !MessageDigest.isEqual(
                configuredToken.getBytes(StandardCharsets.UTF_8),
                fileToken.getBytes(StandardCharsets.UTF_8))) {
            throw new IllegalStateException("Metrics scrape token sources do not match");
        }
        this.scrapeToken = configuredToken.isBlank() ? fileToken : configuredToken;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String requestUri = request.getRequestURI();
        String contextPath = request.getContextPath();
        if (!contextPath.isEmpty() && requestUri.startsWith(contextPath)) {
            requestUri = requestUri.substring(contextPath.length());
        }
        return !PROMETHEUS_PATH.equals(requestUri);
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String authorization = request.getHeader("Authorization");
        if (hasValidScrapeToken(authorization)) {
            SecurityContextHolder.getContext().setAuthentication(
                    new UsernamePasswordAuthenticationToken(
                            "metrics-scraper",
                            null,
                            List.of(new SimpleGrantedAuthority("ROLE_METRICS"))
                    )
            );
        }
        filterChain.doFilter(request, response);
    }

    private boolean hasValidScrapeToken(String authorization) {
        if (scrapeToken.isBlank() || authorization == null || !authorization.startsWith(BEARER_PREFIX)) {
            return false;
        }
        byte[] expected = scrapeToken.getBytes(StandardCharsets.UTF_8);
        byte[] provided = authorization.substring(BEARER_PREFIX.length()).getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(expected, provided);
    }

    private String readTokenFile(String tokenFile) {
        String path = normalize(tokenFile);
        if (path.isBlank()) {
            return "";
        }
        try {
            return normalize(Files.readString(Path.of(path), StandardCharsets.UTF_8));
        } catch (NoSuchFileException ex) {
            return "";
        } catch (IOException ex) {
            throw new IllegalStateException("Metrics scrape token file cannot be read", ex);
        }
    }

    private String normalize(String value) {
        return value == null ? "" : value.trim();
    }
}
