package com.medicare.backend.features.auth.service.impl;

import com.medicare.backend.config.security.JwtService;
import com.medicare.backend.core.exception.DependencyUnavailableException;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.service.RefreshTokenSessionService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.Collections;

@Service
@RequiredArgsConstructor
public class RefreshTokenSessionServiceImpl implements RefreshTokenSessionService {

    private static final String SESSION_PREFIX = "auth:refresh:jti:";
    private static final String USER_SESSIONS_PREFIX = "auth:refresh:user:";

    private final JwtService jwtService;
    private final RedisTemplate<String, Object> redisTemplate;

    @Value("${app.jwt.refresh-token-expiration}")
    private long refreshExpiration;

    @Override
    public String issue(User user) {
        String token = jwtService.generateRefreshToken(user);
        String jti = jwtService.extractJti(token);
        Duration ttl = Duration.ofMillis(refreshExpiration);

        try {
            redisTemplate.opsForValue().set(sessionKey(jti), hash(token), ttl);
            redisTemplate.opsForSet().add(userSessionsKey(user), jti);
            redisTemplate.expire(userSessionsKey(user), ttl);
        } catch (DataAccessException ex) {
            throw dependencyUnavailable(ex);
        }
        return token;
    }

    @Override
    public boolean consume(User user, String refreshToken) {
        String jti = jwtService.extractJti(refreshToken);
        try {
            Object storedHash = redisTemplate.opsForValue().getAndDelete(sessionKey(jti));
            if (storedHash == null || !hash(refreshToken).equals(String.valueOf(storedHash))) {
                return false;
            }

            redisTemplate.opsForSet().remove(userSessionsKey(user), jti);
            return true;
        } catch (DataAccessException ex) {
            throw dependencyUnavailable(ex);
        }
    }

    @Override
    public void revokeAll(User user) {
        try {
            String userKey = userSessionsKey(user);
            for (Object jti : OptionalSetMembers.members(redisTemplate, userKey)) {
                redisTemplate.delete(sessionKey(String.valueOf(jti)));
            }
            redisTemplate.delete(userKey);
        } catch (DataAccessException ex) {
            throw dependencyUnavailable(ex);
        }
    }

    private DependencyUnavailableException dependencyUnavailable(DataAccessException ex) {
        return new DependencyUnavailableException("Refresh token session store unavailable", ex);
    }

    private String sessionKey(String jti) {
        return SESSION_PREFIX + jti;
    }

    private String userSessionsKey(User user) {
        return USER_SESSIONS_PREFIX + user.getId();
    }

    private String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8));
            StringBuilder result = new StringBuilder(digest.length * 2);
            for (byte value : digest) {
                result.append(String.format("%02x", value));
            }
            return result.toString();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }

    private static final class OptionalSetMembers {
        private OptionalSetMembers() {
        }

        private static java.util.Set<Object> members(RedisTemplate<String, Object> redisTemplate, String key) {
            java.util.Set<Object> members = redisTemplate.opsForSet().members(key);
            return members == null ? Collections.emptySet() : members;
        }
    }
}
