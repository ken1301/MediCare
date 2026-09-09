package com.medicare.backend.features.auth.service.impl;

import com.medicare.backend.config.security.JwtService;
import com.medicare.backend.features.auth.entity.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.SetOperations;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doThrow;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.medicare.backend.core.exception.DependencyUnavailableException;

@ExtendWith(MockitoExtension.class)
class RefreshTokenSessionServiceImplTest {

    @Mock private JwtService jwtService;
    @Mock private RedisTemplate<String, Object> redisTemplate;
    @Mock private ValueOperations<String, Object> valueOperations;
    @Mock private SetOperations<String, Object> setOperations;

    private RefreshTokenSessionServiceImpl service;
    private User user;

    @BeforeEach
    void setUp() {
        service = new RefreshTokenSessionServiceImpl(jwtService, redisTemplate);
        ReflectionTestUtils.setField(service, "refreshExpiration", 604800000L);
        user = User.builder().email("patient@example.com").fullName("Patient").build();
        user.setId(42L);
        lenient().when(redisTemplate.opsForSet()).thenReturn(setOperations);
    }

    @Test
    void issue_storesOnlyHashAndTracksJti() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(jwtService.generateRefreshToken(user)).thenReturn("refresh-token");
        when(jwtService.extractJti("refresh-token")).thenReturn("jti-1");

        String result = service.issue(user);

        assertTrue(result.equals("refresh-token"));
        ArgumentCaptor<Object> storedValue = ArgumentCaptor.forClass(Object.class);
        verify(valueOperations).set(eq("auth:refresh:jti:jti-1"), storedValue.capture(), eq(Duration.ofMillis(604800000L)));
        assertNotEquals("refresh-token", storedValue.getValue());
        verify(setOperations).add("auth:refresh:user:42", "jti-1");
    }

    @Test
    void consume_atomicallyDeletesValidSessionAndRejectsReplay() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(jwtService.extractJti("refresh-token")).thenReturn("jti-1");
        when(valueOperations.getAndDelete("auth:refresh:jti:jti-1"))
                .thenReturn(hashForTest("refresh-token"))
                .thenReturn(null);

        assertTrue(service.consume(user, "refresh-token"));
        assertFalse(service.consume(user, "refresh-token"));
        verify(setOperations).remove("auth:refresh:user:42", "jti-1");
    }

    @Test
    void revokeAll_deletesTrackedSessionsAndIndex() {
        when(setOperations.members("auth:refresh:user:42")).thenReturn(Set.of("jti-1", "jti-2"));

        service.revokeAll(user);

        verify(redisTemplate).delete("auth:refresh:jti:jti-1");
        verify(redisTemplate).delete("auth:refresh:jti:jti-2");
        verify(redisTemplate).delete("auth:refresh:user:42");
    }

    @Test
    void issue_failsClosedWhenRedisIsUnavailable() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(jwtService.generateRefreshToken(user)).thenReturn("refresh-token");
        when(jwtService.extractJti("refresh-token")).thenReturn("jti-1");
        doThrow(new DataAccessResourceFailureException("redis unavailable"))
                .when(valueOperations).set(eq("auth:refresh:jti:jti-1"), eq(hashForTest("refresh-token")), eq(Duration.ofMillis(604800000L)));

        assertThrows(DependencyUnavailableException.class, () -> service.issue(user));
    }

    @Test
    void consume_failsClosedWhenRedisIsUnavailable() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(jwtService.extractJti("refresh-token")).thenReturn("jti-1");
        when(valueOperations.getAndDelete("auth:refresh:jti:jti-1"))
                .thenThrow(new DataAccessResourceFailureException("redis unavailable"));

        assertThrows(DependencyUnavailableException.class, () -> service.consume(user, "refresh-token"));
    }

    @Test
    void revokeAll_failsClosedWhenRedisIsUnavailable() {
        when(setOperations.members("auth:refresh:user:42"))
                .thenThrow(new DataAccessResourceFailureException("redis unavailable"));

        assertThrows(DependencyUnavailableException.class, () -> service.revokeAll(user));
    }

    private String hashForTest(String value) {
        return (String) ReflectionTestUtils.invokeMethod(service, "hash", value);
    }
}
