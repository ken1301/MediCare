package com.medicare.backend.core.ratelimit;

import com.medicare.backend.core.exception.DependencyUnavailableException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;

@Component
@RequiredArgsConstructor
public class RedisAtomicCounter {

    private static final DefaultRedisScript<Long> INCREMENT_WITH_TTL = new DefaultRedisScript<>("""
            local current = redis.call('INCR', KEYS[1])
            local ttl = redis.call('PTTL', KEYS[1])
            if current == 1 or ttl < 0 then
                redis.call('PEXPIRE', KEYS[1], ARGV[1])
            end
            return current
            """, Long.class);

    private final StringRedisTemplate redisTemplate;

    public long increment(String key, Duration window) {
        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException("Rate-limit key must not be null or blank");
        }
        if (window == null || window.isZero() || window.isNegative()) {
            throw new IllegalArgumentException("Rate-limit window must be positive");
        }

        try {
            Long count = redisTemplate.execute(
                    INCREMENT_WITH_TTL,
                    List.of(key),
                    Long.toString(window.toMillis())
            );
            if (count == null) {
                throw new DependencyUnavailableException(
                        "Rate-limit store returned no result",
                        new IllegalStateException("Redis rate-limit counter returned no result")
                );
            }
            return count;
        } catch (DependencyUnavailableException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw new DependencyUnavailableException("Rate-limit store unavailable", ex);
        }
    }
}
