package com.medicare.backend.core.ratelimit;

import com.medicare.backend.core.exception.DependencyUnavailableException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.RedisSystemException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class RedisAtomicCounterTest {

    @Test
    void incrementExecutesAtomicCounterAndTtlScript() {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        when(redisTemplate.execute(any(RedisScript.class), eq(List.of("rate:key")), eq("60000")))
                .thenReturn(3L);
        RedisAtomicCounter counter = new RedisAtomicCounter(redisTemplate);

        long result = counter.increment("rate:key", Duration.ofMinutes(1));

        ArgumentCaptor<RedisScript<Long>> script = ArgumentCaptor.forClass(RedisScript.class);
        verify(redisTemplate).execute(script.capture(), eq(List.of("rate:key")), eq("60000"));
        assertEquals(3L, result);
        assertTrue(script.getValue().getScriptAsString().contains("PEXPIRE"));
        assertTrue(script.getValue().getScriptAsString().contains("PTTL"));
    }

    @Test
    void incrementRejectsInvalidWindowsBeforeCallingRedis() {
        RedisAtomicCounter counter = new RedisAtomicCounter(mock(StringRedisTemplate.class));

        assertThrows(IllegalArgumentException.class,
                () -> counter.increment("rate:key", Duration.ZERO));
    }

    @Test
    void incrementRejectsBlankKeysBeforeCallingRedis() {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        RedisAtomicCounter counter = new RedisAtomicCounter(redisTemplate);

        assertThrows(IllegalArgumentException.class,
                () -> counter.increment(" ", Duration.ofMinutes(1)));

        verifyNoInteractions(redisTemplate);
    }

    @Test
    void incrementMapsNullRedisResultToDependencyUnavailable() {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        when(redisTemplate.execute(any(RedisScript.class), eq(List.of("rate:key")), eq("60000")))
                .thenReturn(null);
        RedisAtomicCounter counter = new RedisAtomicCounter(redisTemplate);

        assertThrows(DependencyUnavailableException.class,
                () -> counter.increment("rate:key", Duration.ofMinutes(1)));
    }

    @Test
    void incrementMapsRedisClientFailureToDependencyUnavailable() {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        when(redisTemplate.execute(any(RedisScript.class), eq(List.of("rate:key")), eq("60000")))
                .thenThrow(new RedisSystemException("redis unavailable", new RuntimeException("timeout")));
        RedisAtomicCounter counter = new RedisAtomicCounter(redisTemplate);

        assertThrows(DependencyUnavailableException.class,
                () -> counter.increment("rate:key", Duration.ofMinutes(1)));
    }
}
