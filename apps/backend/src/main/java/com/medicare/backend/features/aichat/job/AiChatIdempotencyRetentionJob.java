package com.medicare.backend.features.aichat.job;

import com.medicare.backend.features.aichat.repository.AiChatIdempotencyRecordRepository;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Slf4j
@Component
@RequiredArgsConstructor
public class AiChatIdempotencyRetentionJob {

    private final AiChatIdempotencyRecordRepository repository;

    @Value("${app.ai.idempotency-retention.cron:0 30 * * * *}")
    private String configuredCron = "0 30 * * * *";

    @PostConstruct
    void validateRetentionSchedule() {
        if (configuredCron == null || configuredCron.isBlank()) {
            throw new IllegalStateException("app.ai.idempotency-retention.cron must be configured");
        }
    }

    @Scheduled(cron = "${app.ai.idempotency-retention.cron:0 30 * * * *}")
    @Transactional
    public void purgeExpiredRecords() {
        int deletedCount = repository.deleteExpiredRecords(Instant.now());
        if (deletedCount > 0) {
            log.info("AI idempotency retention completed deletedCount={}", deletedCount);
        }
    }
}