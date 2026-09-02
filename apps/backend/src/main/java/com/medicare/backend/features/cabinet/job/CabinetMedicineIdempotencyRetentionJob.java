package com.medicare.backend.features.cabinet.job;

import com.medicare.backend.features.cabinet.repository.CabinetMedicineIdempotencyRecordRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Slf4j
@Component
@RequiredArgsConstructor
public class CabinetMedicineIdempotencyRetentionJob {

    private final CabinetMedicineIdempotencyRecordRepository repository;

    @Scheduled(cron = "0 45 * * * *")
    @Transactional
    public void purgeExpired() {
        int deletedCount = repository.deleteExpired(Instant.now());
        if (deletedCount > 0) {
            log.info("Cabinet medicine idempotency retention completed deletedCount={}", deletedCount);
        }
    }
}