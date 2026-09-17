package com.medicare.backend.features.ai;

import com.medicare.backend.core.exception.RateLimitExceededException;
import com.medicare.backend.core.exception.UpstreamServiceException;
import com.medicare.backend.core.ratelimit.RedisAtomicCounter;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.Locale;

@Component
@RequiredArgsConstructor
@Slf4j
public class AiQuotaService {

    private static final String METRIC_QUOTA_OUTCOME = "medicare.ai.quota.outcome";
    private static final int MAX_QUOTA_LIMIT = 1_000_000;
    private static final String TAG_OPERATION = "operation";
    private static final String TAG_OUTCOME = "outcome";

    private static final String OUTCOME_ALLOWED = "allowed";
    private static final String OUTCOME_EXCEEDED = "exceeded";
    private static final String OUTCOME_ERROR = "error";

    public static final String OPERATION_CHAT = "chat";
    public static final String OPERATION_OCR = "ocr";

    private final RedisAtomicCounter redisAtomicCounter;
    private final MeterRegistry meterRegistry;

    @Value("${app.ai.quota.chat.per-minute:10}")
    private int chatPerMinuteLimit = 10;

    @Value("${app.ai.quota.chat.per-day:100}")
    private int chatPerDayLimit = 100;

    @Value("${app.ai.quota.ocr.per-minute:5}")
    private int ocrPerMinuteLimit = 5;

    @Value("${app.ai.quota.ocr.per-day:30}")
    private int ocrPerDayLimit = 30;

    @PostConstruct
    void validateQuotaConfiguration() {
        validateLimit("chat per-minute", chatPerMinuteLimit);
        validateLimit("chat per-day", chatPerDayLimit);
        validateLimit("ocr per-minute", ocrPerMinuteLimit);
        validateLimit("ocr per-day", ocrPerDayLimit);
    }

    private void validateLimit(String name, int value) {
        if (value <= 0 || value > MAX_QUOTA_LIMIT) {
            throw new IllegalStateException("AI quota " + name + " must be between 1 and " + MAX_QUOTA_LIMIT);
        }
    }

    public void checkQuota(Long userId, String rawOperation) {
        if (userId == null) {
            throw new IllegalArgumentException("User ID required for AI quota check");
        }

        String operation = normalizeOperation(rawOperation);
        int minuteLimit = getMinuteLimit(operation);
        int dayLimit = getDayLimit(operation);

        String userHash = hashUserId(userId);
        String minuteKey = "ai:quota:" + operation + ":minute:" + userHash;
        String dayKey = "ai:quota:" + operation + ":day:" + userHash;

        try {
            long minuteCount = redisAtomicCounter.increment(minuteKey, Duration.ofMinutes(1));
            if (minuteCount > minuteLimit) {
                recordMetric(operation, OUTCOME_EXCEEDED);
                throw new RateLimitExceededException("Bạn đã vượt quá giới hạn lượt sử dụng AI (" + operation + "). Vui lòng thử lại sau.");
            }

            long dayCount = redisAtomicCounter.increment(dayKey, Duration.ofDays(1));
            if (dayCount > dayLimit) {
                recordMetric(operation, OUTCOME_EXCEEDED);
                throw new RateLimitExceededException("Bạn đã vượt quá giới hạn lượt sử dụng AI (" + operation + "). Vui lòng thử lại sau.");
            }

            recordMetric(operation, OUTCOME_ALLOWED);
        } catch (RateLimitExceededException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("Redis error while checking AI quota for operation: {}", operation);
            recordMetric(operation, OUTCOME_ERROR);
            throw new UpstreamServiceException("Không thể xác thực giới hạn sử dụng AI. Vui lòng thử lại sau.", ex);
        }
    }

    private String normalizeOperation(String rawOperation) {
        if (rawOperation == null) {
            return OPERATION_CHAT;
        }
        String op = rawOperation.trim().toLowerCase(Locale.ROOT);
        if (OPERATION_OCR.equals(op)) {
            return OPERATION_OCR;
        }
        return OPERATION_CHAT;
    }

    private int getMinuteLimit(String operation) {
        return OPERATION_OCR.equals(operation) ? ocrPerMinuteLimit : chatPerMinuteLimit;
    }

    private int getDayLimit(String operation) {
        return OPERATION_OCR.equals(operation) ? ocrPerDayLimit : chatPerDayLimit;
    }

    private String hashUserId(Long userId) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(String.valueOf(userId).getBytes(StandardCharsets.UTF_8));
            StringBuilder hexString = new StringBuilder();
            for (byte b : hash) {
                String hex = Integer.toHexString(0xff & b);
                if (hex.length() == 1) {
                    hexString.append('0');
                }
                hexString.append(hex);
            }
            return hexString.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm not available", e);
        }
    }

    private void recordMetric(String operation, String outcome) {
        try {
            meterRegistry.counter(METRIC_QUOTA_OUTCOME, TAG_OPERATION, operation, TAG_OUTCOME, outcome).increment();
        } catch (RuntimeException ex) {
            // Observability must not block operation execution on metric failure
        }
    }
}
