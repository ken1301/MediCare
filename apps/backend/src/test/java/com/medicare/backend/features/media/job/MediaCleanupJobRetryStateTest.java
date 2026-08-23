package com.medicare.backend.features.media.job;

import com.medicare.backend.features.doctorverification.enums.VerificationStatus;
import com.medicare.backend.features.doctorverification.repository.DoctorVerificationRepository;
import com.medicare.backend.features.media.config.MediaCleanupProperties;
import com.medicare.backend.features.media.enums.MediaFileStatus;
import com.medicare.backend.features.media.repository.MediaFileRepository;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MediaCleanupJobRetryStateTest {

    @Mock
    private MediaFileRepository mediaFileRepository;

    @Mock
    private DoctorVerificationRepository doctorVerificationRepository;

    @Mock
    private MediaCleanupProcessor processor;

    @Mock
    private MediaCleanupRetryService retryService;

    @Test
    void phaseFailureRecordsRetryStateAndExhaustionMetric() {
        MediaCleanupProperties properties = new MediaCleanupProperties(true, "0 0 * * * *", 10, 24, 30);
        properties.setMaxCleanupAttempts(3);
        SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
        MediaCleanupJob job = new MediaCleanupJob(
                properties,
                mediaFileRepository,
                doctorVerificationRepository,
                processor,
                meterRegistry,
                retryService
        );

        when(mediaFileRepository.findExpiredStagedIds(
                eq("doctor-verifications"),
                eq(MediaFileStatus.STAGED),
                any(Instant.class),
                eq(3),
                any(Instant.class),
                any(Pageable.class)
        )).thenReturn(List.of(42L));
        when(doctorVerificationRepository.findExpiredRejectedIds(
                eq(VerificationStatus.REJECTED),
                any(Instant.class),
                eq(3),
                any(Instant.class),
                any(Pageable.class)
        )).thenReturn(List.of());
        when(mediaFileRepository.findPendingDeleteIds(
                eq(MediaFileStatus.PENDING_DELETE),
                eq(3),
                any(Instant.class),
                any(Pageable.class)
        )).thenReturn(List.of());
        doThrow(new IllegalStateException("disk lock")).when(processor)
                .processExpiredStaged(eq(42L), any(Instant.class));
        when(retryService.recordMediaFailure(eq(42L), any(Instant.class), eq(3))).thenReturn(3);

        job.runCleanup();

        verify(retryService).recordMediaFailure(eq(42L), any(Instant.class), eq(3));
        assertThat(meterRegistry.counter(
                "media.cleanup.processed",
                "phase", "phase1_staged",
                "status", "exhausted"
        ).count()).isEqualTo(1.0);
    }
}