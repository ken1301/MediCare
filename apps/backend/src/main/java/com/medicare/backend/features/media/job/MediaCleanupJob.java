package com.medicare.backend.features.media.job;

import com.medicare.backend.features.doctorverification.enums.VerificationStatus;
import com.medicare.backend.features.doctorverification.repository.DoctorVerificationRepository;
import com.medicare.backend.features.media.config.MediaCleanupProperties;
import com.medicare.backend.features.media.enums.MediaFileStatus;
import com.medicare.backend.features.media.repository.MediaFileRepository;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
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
    private final MediaCleanupRetryService retryService;

    @Autowired
    public MediaCleanupJob(
            MediaCleanupProperties properties,
            MediaFileRepository mediaFileRepository,
            DoctorVerificationRepository doctorVerificationRepository,
            MediaCleanupProcessor processor,
            MeterRegistry meterRegistry,
            MediaCleanupRetryService retryService
    ) {
        this.properties = properties;
        this.mediaFileRepository = mediaFileRepository;
        this.doctorVerificationRepository = doctorVerificationRepository;
        this.processor = processor;
        this.meterRegistry = meterRegistry;
        this.retryService = retryService;
    }

    // Kept for focused unit tests and callers that construct the job directly.
    public MediaCleanupJob(
            MediaCleanupProperties properties,
            MediaFileRepository mediaFileRepository,
            DoctorVerificationRepository doctorVerificationRepository,
            MediaCleanupProcessor processor,
            MeterRegistry meterRegistry
    ) {
        this(properties, mediaFileRepository, doctorVerificationRepository, processor, meterRegistry, null);
    }

    @Scheduled(cron = "${app.media.cleanup.cron:0 0 * * * *}")
    public void runCleanup() {
        log.info("Starting media cleanup job batchSize={} maxAttempts={} retryDelayMinutes={}",
                properties.getBatchSize(), properties.getMaxCleanupAttempts(), properties.getRetryDelayMinutes());

        Pageable pageable = PageRequest.of(0, properties.getBatchSize());
        Instant retryBefore = Instant.now().minus(properties.getRetryDelayMinutes(), ChronoUnit.MINUTES);

        // Phase 1: Expired STAGED doctor-verifications only
        runPhase1Staged(pageable, retryBefore);

        // Phase 2: Expired REJECTED verification documents
        runPhase2Rejected(pageable, retryBefore);

        // Phase 3: PENDING_DELETE assets
        runPhase3PendingDelete(pageable, retryBefore);

        log.info("Finished media cleanup job");
    }

    private void runPhase1Staged(Pageable pageable, Instant retryBefore) {
        Instant cutoff = Instant.now().minus(properties.getStagedRetentionHours(), ChronoUnit.HOURS);
        List<Long> ids = mediaFileRepository.findExpiredStagedIds(
                CATEGORY_DOCTOR_VERIFICATIONS,
                MediaFileStatus.STAGED,
                cutoff,
                properties.getMaxCleanupAttempts(),
                retryBefore,
                pageable
        );
        log.info("Phase 1: Found {} retryable expired staged records", ids.size());

        for (Long id : ids) {
            try {
                processor.processExpiredStaged(id, cutoff);
                recordMetric("phase1_staged", "success", null);
            } catch (Exception e) {
                handleMediaFailure("phase1_staged", id, e);
            }
        }
    }

    private void runPhase2Rejected(Pageable pageable, Instant retryBefore) {
        Instant cutoff = Instant.now().minus(properties.getRejectedVerificationRetentionDays(), ChronoUnit.DAYS);
        List<Long> ids = doctorVerificationRepository.findExpiredRejectedIds(
                VerificationStatus.REJECTED,
                cutoff,
                properties.getMaxCleanupAttempts(),
                retryBefore,
                pageable
        );
        log.info("Phase 2: Found {} retryable expired rejected records", ids.size());

        for (Long id : ids) {
            try {
                processor.processExpiredRejectedVerification(id, cutoff);
                recordMetric("phase2_rejected", "success", null);
            } catch (Exception e) {
                handleVerificationFailure("phase2_rejected", id, e);
            }
        }
    }

    private void runPhase3PendingDelete(Pageable pageable, Instant retryBefore) {
        List<Long> ids = mediaFileRepository.findPendingDeleteIds(
                MediaFileStatus.PENDING_DELETE,
                properties.getMaxCleanupAttempts(),
                retryBefore,
                pageable
        );
        log.info("Phase 3: Found {} retryable pending delete records", ids.size());

        for (Long id : ids) {
            try {
                processor.processPendingDeleteMedia(id);
                recordMetric("phase3_pending_delete", "success", null);
            } catch (Exception e) {
                handleMediaFailure("phase3_pending_delete", id, e);
            }
        }
    }

    private void handleMediaFailure(String phase, Long id, Exception exception) {
        log.error("{} failed for id={}: exception={}", phase, id, exception.getClass().getSimpleName());
        recordMetric(phase, "failure", exception.getClass().getSimpleName());
        if (retryService == null) {
            return;
        }

        try {
            int attempts = retryService.recordMediaFailure(id, Instant.now(), properties.getMaxCleanupAttempts());
            if (attempts >= properties.getMaxCleanupAttempts()) {
                log.error("{} exhausted retry attempts for id={}", phase, id);
                recordMetric(phase, "exhausted", null);
            }
        } catch (RuntimeException trackingException) {
            log.error("{} could not persist retry state for id={}: exception={}",
                    phase, id, trackingException.getClass().getSimpleName());
        }
    }

    private void handleVerificationFailure(String phase, Long id, Exception exception) {
        log.error("{} failed for id={}: exception={}", phase, id, exception.getClass().getSimpleName());
        recordMetric(phase, "failure", exception.getClass().getSimpleName());
        if (retryService == null) {
            return;
        }

        try {
            int attempts = retryService.recordVerificationFailure(id, Instant.now(), properties.getMaxCleanupAttempts());
            if (attempts >= properties.getMaxCleanupAttempts()) {
                log.error("{} exhausted retry attempts for id={}", phase, id);
                recordMetric(phase, "exhausted", null);
            }
        } catch (RuntimeException trackingException) {
            log.error("{} could not persist retry state for id={}: exception={}",
                    phase, id, trackingException.getClass().getSimpleName());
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
