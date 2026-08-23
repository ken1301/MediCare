package com.medicare.backend.features.auth.job;

import com.medicare.backend.features.auth.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Slf4j
@Component
@RequiredArgsConstructor
public class AuthRetentionJob {

    private final UserRepository userRepository;

    @Scheduled(cron = "${app.auth.retention.cron:0 0 * * * *}")
    @Transactional
    public void purgeExpiredResetTokens() {
        int clearedCount = userRepository.clearExpiredResetPasswordTokens(Instant.now());
        if (clearedCount > 0) {
            log.info("Cleared {} expired password reset tokens", clearedCount);
        }
    }
}
