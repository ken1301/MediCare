package com.carenest.backend.features.auth.service;

import com.carenest.backend.core.exception.RateLimitExceededException;
import com.carenest.backend.core.ratelimit.RedisAtomicCounter;
import com.carenest.backend.features.auth.service.AuthRateLimitService.Operation;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuthRateLimitServiceTest {

    @Test
    void loginUsesSeparateHashedSourceAndCanonicalSubjectCounters() {
        RedisAtomicCounter counter = mock(RedisAtomicCounter.class);
        when(counter.increment(anyString(), any())).thenReturn(1L);
        AuthRateLimitService service = new AuthRateLimitService(counter);

        service.enforce(Operation.LOGIN, " 198.51.100.25 ", " Patient@Example.COM ");

        ArgumentCaptor<String> keys = ArgumentCaptor.forClass(String.class);
        verify(counter, times(2)).increment(keys.capture(), any(Duration.class));
        assertEquals(2, keys.getAllValues().stream().distinct().count());
        assertFalse(keys.getAllValues().stream().anyMatch(key ->
                key.contains("198.51.100.25") || key.contains("patient@example.com")));
    }

    @Test
    void sourceLimitRejectsTheNextLoginWithoutConsumingSubjectQuota() {
        RedisAtomicCounter counter = mock(RedisAtomicCounter.class);
        when(counter.increment(anyString(), any())).thenReturn(11L);
        AuthRateLimitService service = new AuthRateLimitService(counter);

        assertThrows(RateLimitExceededException.class,
                () -> service.enforce(Operation.LOGIN, "198.51.100.25", "patient@example.com"));

        verify(counter).increment(anyString(), any(Duration.class));
    }

    @Test
    void accountLimitRejectsDistributedCredentialStuffing() {
        RedisAtomicCounter counter = mock(RedisAtomicCounter.class);
        when(counter.increment(anyString(), any())).thenReturn(1L, 6L);
        AuthRateLimitService service = new AuthRateLimitService(counter);

        assertThrows(RateLimitExceededException.class,
                () -> service.enforce(Operation.LOGIN, "198.51.100.25", "patient@example.com"));

        verify(counter, times(2)).increment(anyString(), any(Duration.class));
    }

    @Test
    void googleLoginUsesOnlyTheSourceCounter() {
        RedisAtomicCounter counter = mock(RedisAtomicCounter.class);
        when(counter.increment(anyString(), any())).thenReturn(1L);
        AuthRateLimitService service = new AuthRateLimitService(counter);

        service.enforce(Operation.GOOGLE_LOGIN, "198.51.100.25", null);

        verify(counter).increment(anyString(), any(Duration.class));
    }
}
