package com.carenest.backend.features.media.job;

import com.carenest.backend.features.doctorverification.enums.VerificationStatus;
import com.carenest.backend.features.doctorverification.repository.DoctorVerificationRepository;
import com.carenest.backend.features.media.config.MediaCleanupProperties;
import com.carenest.backend.features.media.enums.MediaFileStatus;
import com.carenest.backend.features.media.repository.MediaFileRepository;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Component
@ConditionalOnProperty(prefix = "app.media.cleanup", name = "enabled", havingValue = "true", matchIfMissing = true)
public class MediaCleanupJob {

    private static final Logger log = LoggerFactory.getLogger(MediaCleanupJob.class);

    private static final String CATEGORY_DOCTOR_VERIFICATIONS = "doctor-verifications";

    private final MediaCleanupProperties properties;
    private final MediaFileRepository mediaFileRepository;
    private final DoctorVerificationRepository doctorVerificationRepository;
    private final MediaCleanupProcessor processor;
    private final MeterRegistry meterRegistry;

    public MediaCleanupJob(
            MediaCleanupProperties properties,
            MediaFileRepository mediaFileRepository,
            DoctorVerificationRepository doctorVerificationRepository,
            MediaCleanupProcessor processor,
            MeterRegistry meterRegistry
    ) {
        this.properties = properties;
        this.mediaFileRepository = mediaFileRepository;
        this.doctorVerificationRepository = doctorVerificationRepository;
        this.processor = processor;
        this.meterRegistry = meterRegistry;
    }

    @Scheduled(cron = "${app.media.cleanup.cron:0 0 * * * *}")
    public void runCleanup() {
        log.info("Starting media cleanup job batchSize={}", properties.getBatchSize());

        Pageable pageable = PageRequest.of(0, properties.getBatchSize());

        // Phase 1: Expired STAGED doctor-verifications only
        runPhase1Staged(pageable);

        // Phase 2: Expired REJECTED verification documents
        runPhase2Rejected(pageable);

        // Phase 3: PENDING_DELETE assets
        runPhase3PendingDelete(pageable);

        log.info("Finished media cleanup job");
    }

    private void runPhase1Staged(Pageable pageable) {
        Instant cutoff = Instant.now().minus(properties.getStagedRetentionHours(), ChronoUnit.HOURS);
        List<Long> ids = mediaFileRepository.findExpiredStagedIds(
                CATEGORY_DOCTOR_VERIFICATIONS,
                MediaFileStatus.STAGED,
                cutoff,
                pageable
        );
        log.info("Phase 1: Found {} expired staged records", ids.size());

        for (Long id : ids) {
            try {
                processor.processExpiredStaged(id, cutoff);
                recordMetric("phase1_staged", "success", null);
            } catch (Exception e) {
                log.error("Phase 1 failed for id={}: exception={}", id, e.getClass().getSimpleName());
                recordMetric("phase1_staged", "failure", e.getClass().getSimpleName());
            }
        }
    }

    private void runPhase2Rejected(Pageable pageable) {
        Instant cutoff = Instant.now().minus(properties.getRejectedVerificationRetentionDays(), ChronoUnit.DAYS);
        List<Long> ids = doctorVerificationRepository.findExpiredRejectedIds(
                VerificationStatus.REJECTED,
                cutoff,
                pageable
        );
        log.info("Phase 2: Found {} expired rejected records", ids.size());

        for (Long id : ids) {
            try {
                processor.processExpiredRejectedVerification(id, cutoff);
                recordMetric("phase2_rejected", "success", null);
            } catch (Exception e) {
                log.error("Phase 2 failed for id={}: exception={}", id, e.getClass().getSimpleName());
                recordMetric("phase2_rejected", "failure", e.getClass().getSimpleName());
            }
        }
    }

    private void runPhase3PendingDelete(Pageable pageable) {
        List<Long> ids = mediaFileRepository.findPendingDeleteIds(
                MediaFileStatus.PENDING_DELETE,
                pageable
        );
        log.info("Phase 3: Found {} pending delete records", ids.size());

        for (Long id : ids) {
            try {
                processor.processPendingDeleteMedia(id);
                recordMetric("phase3_pending_delete", "success", null);
            } catch (Exception e) {
                log.error("Phase 3 failed for id={}: exception={}", id, e.getClass().getSimpleName());
                recordMetric("phase3_pending_delete", "failure", e.getClass().getSimpleName());
            }
        }
    }

    private void recordMetric(String phase, String status, String exceptionClass) {
        if (meterRegistry == null) {
            return;
        }
        if (exceptionClass != null) {
            meterRegistry.counter("media.cleanup.processed", "phase", phase, "status", status, "exception", exceptionClass).increment();
        } else {
            meterRegistry.counter("media.cleanup.processed", "phase", phase, "status", status).increment();
        }
    }
}
