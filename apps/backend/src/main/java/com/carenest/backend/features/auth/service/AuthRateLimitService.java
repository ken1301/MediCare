package com.carenest.backend.features.auth.service;

import com.carenest.backend.core.exception.RateLimitExceededException;
import com.carenest.backend.core.ratelimit.RedisAtomicCounter;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class AuthRateLimitService {

    private static final Duration WINDOW = Duration.ofMinutes(1);
    private static final String LIMIT_MESSAGE = "Quá nhiều yêu cầu. Vui lòng thử lại sau.";

    private final RedisAtomicCounter counter;

    public void enforce(Operation operation, String clientAddress, String subject) {
        enforceLimit(key(operation, "source", normalize(clientAddress)), operation.sourceLimit());

        if (operation.subjectLimit() > 0 && subject != null && !subject.isBlank()) {
            enforceLimit(key(operation, "subject", normalize(subject)), operation.subjectLimit());
        }
    }

    private void enforceLimit(String key, int limit) {
        if (counter.increment(key, WINDOW) > limit) {
            throw new RateLimitExceededException(LIMIT_MESSAGE);
        }
    }

    private String key(Operation operation, String scope, String identifier) {
        return "auth:rate-limit:" + operation.key() + ":" + scope + ":" + hash(identifier);
    }

    private String normalize(String value) {
        if (value == null || value.isBlank()) {
            return "unknown";
        }
        return value.trim().toLowerCase(Locale.ROOT);
    }

    private String hash(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }

    public enum Operation {
        REGISTER("register", 5, 3),
        LOGIN("login", 10, 5),
        GOOGLE_LOGIN("google-login", 10, 0),
        REFRESH("refresh", 30, 10),
        FORGOT_PASSWORD("forgot-password", 5, 5),
        RESET_PASSWORD("reset-password", 10, 5);

        private final String key;
        private final int sourceLimit;
        private final int subjectLimit;

        Operation(String key, int sourceLimit, int subjectLimit) {
            this.key = key;
            this.sourceLimit = sourceLimit;
            this.subjectLimit = subjectLimit;
        }

        String key() {
            return key;
        }

        int sourceLimit() {
            return sourceLimit;
        }

        int subjectLimit() {
            return subjectLimit;
        }
    }
}
