package com.medicare.backend.config.security;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.User;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JwtServiceTest {

    @Test
    void generateToken_acceptsRawUtf8SecretFromEnvironment() {
        JwtService jwtService = new JwtService();
        User userDetails = new User(
                "patient@example.com",
                "password",
                java.util.List.of()
        );

        ReflectionTestUtils.setField(jwtService, "secretKey", "change-me-long-random-jwt-secret-at-least-32-bytes");
        ReflectionTestUtils.setField(jwtService, "jwtExpiration", 900000L);
        ReflectionTestUtils.setField(jwtService, "refreshExpiration", 604800000L);

        String token = jwtService.generateToken(userDetails);

        assertEquals("patient@example.com", jwtService.extractUsername(token));
        assertTrue(jwtService.isTokenValid(token, userDetails));
        assertTrue(jwtService.isAccessTokenValid(token, userDetails));
        assertFalse(jwtService.isRefreshTokenValid(token, userDetails));
    }

    @Test
    void validateSecretConfiguration_rejectsMissingSecret() {
        JwtService jwtService = new JwtService();
        ReflectionTestUtils.setField(jwtService, "secretKey", "");

        assertThrows(IllegalStateException.class, jwtService::validateSecretConfiguration);
    }

    @Test
    void generateRefreshToken_includesNonBlankJti() {
        JwtService jwtService = new JwtService();
        User userDetails = new User("patient@example.com", "password", java.util.List.of());
        ReflectionTestUtils.setField(jwtService, "secretKey", "change-me-long-random-jwt-secret-at-least-32-bytes");
        ReflectionTestUtils.setField(jwtService, "jwtExpiration", 900000L);
        ReflectionTestUtils.setField(jwtService, "refreshExpiration", 604800000L);

        String refreshToken = jwtService.generateRefreshToken(userDetails);
        String jti = jwtService.extractJti(refreshToken);

        assertNotNull(jti);
        assertFalse(jti.trim().isEmpty());
        assertEquals("patient@example.com", jwtService.extractUsername(refreshToken));
        assertTrue(jwtService.isTokenValid(refreshToken, userDetails));
        assertTrue(jwtService.isRefreshTokenValid(refreshToken, userDetails));
        assertFalse(jwtService.isAccessTokenValid(refreshToken, userDetails));
    }

    @Test
    void generateToken_doesNotIncludeJti() {
        JwtService jwtService = new JwtService();
        User userDetails = new User("patient@example.com", "password", java.util.List.of());
        ReflectionTestUtils.setField(jwtService, "secretKey", "change-me-long-random-jwt-secret-at-least-32-bytes");
        ReflectionTestUtils.setField(jwtService, "jwtExpiration", 900000L);
        ReflectionTestUtils.setField(jwtService, "refreshExpiration", 604800000L);

        String accessToken = jwtService.generateToken(userDetails);

        assertNull(jwtService.extractJti(accessToken));
        assertEquals("patient@example.com", jwtService.extractUsername(accessToken));
        assertTrue(jwtService.isTokenValid(accessToken, userDetails));
        assertTrue(jwtService.isAccessTokenValid(accessToken, userDetails));
        assertFalse(jwtService.isRefreshTokenValid(accessToken, userDetails));
    }

    @Test
    void isTokenValid_returnsFalseForExpiredToken() {
        JwtService jwtService = new JwtService();
        User userDetails = new User("patient@example.com", "password", java.util.List.of());
        ReflectionTestUtils.setField(jwtService, "secretKey", "change-me-long-random-jwt-secret-at-least-32-bytes");
        ReflectionTestUtils.setField(jwtService, "jwtExpiration", -1L);
        ReflectionTestUtils.setField(jwtService, "refreshExpiration", 604800000L);

        String expiredToken = jwtService.generateToken(userDetails);

        assertFalse(jwtService.isTokenValid(expiredToken, userDetails));
    }
}
