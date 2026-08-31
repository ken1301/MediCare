package com.medicare.backend.features.ai;

import com.medicare.backend.core.exception.RateLimitExceededException;
import com.medicare.backend.core.exception.UpstreamServiceException;
import com.medicare.backend.core.ratelimit.RedisAtomicCounter;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AiQuotaServiceTest {

    @Mock
    private RedisAtomicCounter redisAtomicCounter;

    private SimpleMeterRegistry meterRegistry;
    private AiQuotaService quotaService;

    @BeforeEach
    void setUp() {
        meterRegistry = new SimpleMeterRegistry();
        quotaService = new AiQuotaService(redisAtomicCounter, meterRegistry);
        ReflectionTestUtils.setField(quotaService, "chatPerMinuteLimit", 10);
        ReflectionTestUtils.setField(quotaService, "chatPerDayLimit", 100);
        ReflectionTestUtils.setField(quotaService, "ocrPerMinuteLimit", 5);
        ReflectionTestUtils.setField(quotaService, "ocrPerDayLimit", 30);
    }

    @Test
    void validateQuotaConfiguration_rejectsNonPositiveAndUnboundedValues() {
        ReflectionTestUtils.setField(quotaService, "chatPerMinuteLimit", 0);
        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(quotaService, "validateQuotaConfiguration"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("chat per-minute");

        ReflectionTestUtils.setField(quotaService, "chatPerMinuteLimit", 10);
        ReflectionTestUtils.setField(quotaService, "ocrPerDayLimit", 1_000_001);
        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(quotaService, "validateQuotaConfiguration"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ocr per-day");
    }

    @Test
    void validateQuotaConfiguration_acceptsConfiguredBounds() {
        ReflectionTestUtils.setField(quotaService, "chatPerMinuteLimit", 1);
        ReflectionTestUtils.setField(quotaService, "chatPerDayLimit", 1_000_000);
        ReflectionTestUtils.setField(quotaService, "ocrPerMinuteLimit", 1);
        ReflectionTestUtils.setField(quotaService, "ocrPerDayLimit", 1_000_000);

        ReflectionTestUtils.invokeMethod(quotaService, "validateQuotaConfiguration");
    }

    @Test
    void checkQuota_allowsRequestWhenWithinLimits() {
        when(redisAtomicCounter.increment(any(), eq(Duration.ofMinutes(1)))).thenReturn(1L);
        when(redisAtomicCounter.increment(any(), eq(Duration.ofDays(1)))).thenReturn(1L);

        quotaService.checkQuota(123L, "chat");

        assertThat(meterRegistry.get("medicare.ai.quota.outcome")
                .tag("operation", "chat")
                .tag("outcome", "allowed")
                .counter().count()).isEqualTo(1.0);
    }

    @Test
    void checkQuota_exceedsMinuteLimit_throwsRateLimitExceededException() {
        when(redisAtomicCounter.increment(any(), eq(Duration.ofMinutes(1)))).thenReturn(11L);

        assertThatThrownBy(() -> quotaService.checkQuota(123L, "chat"))
                .isInstanceOf(RateLimitExceededException.class)
                .hasMessageContaining("Bạn đã vượt quá giới hạn lượt sử dụng AI (chat)");

        assertThat(meterRegistry.get("medicare.ai.quota.outcome")
                .tag("operation", "chat")
                .tag("outcome", "exceeded")
                .counter().count()).isEqualTo(1.0);
    }

    @Test
    void checkQuota_exceedsDayLimit_throwsRateLimitExceededException() {
        when(redisAtomicCounter.increment(any(), eq(Duration.ofMinutes(1)))).thenReturn(1L);
        when(redisAtomicCounter.increment(any(), eq(Duration.ofDays(1)))).thenReturn(101L);

        assertThatThrownBy(() -> quotaService.checkQuota(123L, "chat"))
                .isInstanceOf(RateLimitExceededException.class)
                .hasMessageContaining("Bạn đã vượt quá giới hạn lượt sử dụng AI (chat)");

        assertThat(meterRegistry.get("medicare.ai.quota.outcome")
                .tag("operation", "chat")
                .tag("outcome", "exceeded")
                .counter().count()).isEqualTo(1.0);
    }

    @Test
    void checkQuota_redisError_failsClosedAndThrowsUpstreamServiceException() {
        when(redisAtomicCounter.increment(any(), any())).thenThrow(new RuntimeException("Redis connection refused"));

        assertThatThrownBy(() -> quotaService.checkQuota(123L, "ocr"))
                .isInstanceOf(UpstreamServiceException.class)
                .hasMessageContaining("Không thể xác thực giới hạn sử dụng AI");

        assertThat(meterRegistry.get("medicare.ai.quota.outcome")
                .tag("operation", "ocr")
                .tag("outcome", "error")
                .counter().count()).isEqualTo(1.0);
    }

    @Test
    void checkQuota_redisKeyContainsOnlySHA256UserIdAndFixedLabels() throws Exception {
        Long userId = 999L;
        byte[] hash = MessageDigest.getInstance("SHA-256")
                .digest(String.valueOf(userId).getBytes(StandardCharsets.UTF_8));
        StringBuilder hexString = new StringBuilder();
        for (byte b : hash) {
            String hex = Integer.toHexString(0xff & b);
            if (hex.length() == 1) hexString.append('0');
            hexString.append(hex);
        }
        String expectedHash = hexString.toString();

        when(redisAtomicCounter.increment(any(), eq(Duration.ofMinutes(1)))).thenReturn(1L);
        when(redisAtomicCounter.increment(any(), eq(Duration.ofDays(1)))).thenReturn(1L);

        quotaService.checkQuota(userId, "ocr");

        ArgumentCaptor<String> keyCaptor = ArgumentCaptor.forClass(String.class);
        verify(redisAtomicCounter).increment(keyCaptor.capture(), eq(Duration.ofMinutes(1)));
        verify(redisAtomicCounter).increment(keyCaptor.capture(), eq(Duration.ofDays(1)));

        String minuteKey = keyCaptor.getAllValues().get(0);
        String dayKey = keyCaptor.getAllValues().get(1);

        assertThat(minuteKey).isEqualTo("ai:quota:ocr:minute:" + expectedHash);
        assertThat(dayKey).isEqualTo("ai:quota:ocr:day:" + expectedHash);
        assertThat(minuteKey).doesNotContain("999");
        assertThat(dayKey).doesNotContain("999");
    }

    @Test
    void checkQuota_recordsOnlyBoundedMetrics() {
        when(redisAtomicCounter.increment(any(), eq(Duration.ofMinutes(1)))).thenReturn(1L);
        when(redisAtomicCounter.increment(any(), eq(Duration.ofDays(1)))).thenReturn(1L);

        quotaService.checkQuota(123L, "chat");

        assertThat(meterRegistry.getMeters()).allSatisfy(meter ->
                assertThat(meter.getId().getTags()).allMatch(tag ->
                        tag.getKey().equals("operation") || tag.getKey().equals("outcome")));
    }
}
