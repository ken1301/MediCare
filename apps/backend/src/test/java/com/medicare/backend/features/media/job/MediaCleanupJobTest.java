package com.medicare.backend.features.media.job;

import com.medicare.backend.features.doctorverification.enums.VerificationStatus;
import com.medicare.backend.features.doctorverification.repository.DoctorVerificationRepository;
import com.medicare.backend.features.media.config.MediaCleanupProperties;
import com.medicare.backend.features.media.enums.MediaFileStatus;
import com.medicare.backend.features.media.repository.MediaFileRepository;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MediaCleanupJobTest {

    @Mock
    private MediaFileRepository mediaFileRepository;

    @Mock
    private DoctorVerificationRepository doctorVerificationRepository;

    @Mock
    private MediaCleanupProcessor processor;

    private MeterRegistry meterRegistry;
    private MediaCleanupProperties properties;
    private MediaCleanupJob job;

    @BeforeEach
    void setUp() {
        meterRegistry = new SimpleMeterRegistry();
        properties = new MediaCleanupProperties(true, "0 0 * * * *", 50, 24, 30);
        job = new MediaCleanupJob(properties, mediaFileRepository, doctorVerificationRepository, processor, meterRegistry);
    }

    @Test
    void runCleanup_executesPhasesInOrderWithExactBatchBounds() {
        Pageable expectedPageable = PageRequest.of(0, 50);

        when(mediaFileRepository.findExpiredStagedIds(eq("doctor-verifications"), eq(MediaFileStatus.STAGED), any(Instant.class), eq(5), any(Instant.class), eq(expectedPageable)))
                .thenReturn(List.of(1L, 2L));

        when(doctorVerificationRepository.findExpiredRejectedIds(eq(VerificationStatus.REJECTED), any(Instant.class), eq(5), any(Instant.class), eq(expectedPageable)))
                .thenReturn(List.of(10L, 20L));

        when(mediaFileRepository.findPendingDeleteIds(eq(MediaFileStatus.PENDING_DELETE), eq(5), any(Instant.class), eq(expectedPageable)))
                .thenReturn(List.of(100L, 200L));

        job.runCleanup();

        InOrder inOrder = inOrder(mediaFileRepository, doctorVerificationRepository, processor);

        // Phase 1
        inOrder.verify(mediaFileRepository).findExpiredStagedIds(eq("doctor-verifications"), eq(MediaFileStatus.STAGED), any(Instant.class), eq(5), any(Instant.class), eq(expectedPageable));
        inOrder.verify(processor).processExpiredStaged(eq(1L), any(Instant.class));
        inOrder.verify(processor).processExpiredStaged(eq(2L), any(Instant.class));

        // Phase 2
        inOrder.verify(doctorVerificationRepository).findExpiredRejectedIds(eq(VerificationStatus.REJECTED), any(Instant.class), eq(5), any(Instant.class), eq(expectedPageable));
        inOrder.verify(processor).processExpiredRejectedVerification(eq(10L), any(Instant.class));
        inOrder.verify(processor).processExpiredRejectedVerification(eq(20L), any(Instant.class));

        // Phase 3
        inOrder.verify(mediaFileRepository).findPendingDeleteIds(eq(MediaFileStatus.PENDING_DELETE), eq(5), any(Instant.class), eq(expectedPageable));
        inOrder.verify(processor).processPendingDeleteMedia(100L);
        inOrder.verify(processor).processPendingDeleteMedia(200L);

        assertThat(meterRegistry.counter("media.cleanup.processed", "phase", "phase1_staged", "status", "success").count()).isEqualTo(2.0);
        assertThat(meterRegistry.counter("media.cleanup.processed", "phase", "phase2_rejected", "status", "success").count()).isEqualTo(2.0);
        assertThat(meterRegistry.counter("media.cleanup.processed", "phase", "phase3_pending_delete", "status", "success").count()).isEqualTo(2.0);
    }

    @Test
    void runCleanup_oneItemFailureIsolationInPhase1_doesNotAbortRemainingItems() {
        Pageable pageable = PageRequest.of(0, 50);

        when(mediaFileRepository.findExpiredStagedIds(anyString(), any(), any(), anyInt(), any(Instant.class), eq(pageable)))
                .thenReturn(List.of(1L, 2L, 3L));
        when(doctorVerificationRepository.findExpiredRejectedIds(any(), any(), anyInt(), any(Instant.class), eq(pageable)))
                .thenReturn(List.of());
        when(mediaFileRepository.findPendingDeleteIds(any(), anyInt(), any(Instant.class), eq(pageable)))
                .thenReturn(List.of());

        doAnswer(inv -> {
            Long id = inv.getArgument(0);
            if (Long.valueOf(2L).equals(id)) {
                throw new RuntimeException("Lock conflict");
            }
            return null;
        }).when(processor).processExpiredStaged(anyLong(), any());

        job.runCleanup();

        verify(processor).processExpiredStaged(eq(1L), any(Instant.class));
        verify(processor).processExpiredStaged(eq(2L), any(Instant.class));
        verify(processor).processExpiredStaged(eq(3L), any(Instant.class));

        assertThat(meterRegistry.counter("media.cleanup.processed", "phase", "phase1_staged", "status", "success").count()).isEqualTo(2.0);
        assertThat(meterRegistry.counter("media.cleanup.processed", "phase", "phase1_staged", "status", "failure", "exception", "RuntimeException").count()).isEqualTo(1.0);
    }

    @Test
    void runCleanup_oneItemFailureIsolationInPhase2_doesNotAbortRemainingItems() {
        Pageable pageable = PageRequest.of(0, 50);

        when(mediaFileRepository.findExpiredStagedIds(anyString(), any(), any(), anyInt(), any(Instant.class), eq(pageable)))
                .thenReturn(List.of());
        when(doctorVerificationRepository.findExpiredRejectedIds(any(), any(), anyInt(), any(Instant.class), eq(pageable)))
                .thenReturn(List.of(10L, 20L, 30L));
        when(mediaFileRepository.findPendingDeleteIds(any(), anyInt(), any(Instant.class), eq(pageable)))
                .thenReturn(List.of());

        doAnswer(inv -> {
            Long id = inv.getArgument(0);
            if (Long.valueOf(20L).equals(id)) {
                throw new RuntimeException("Lock conflict");
            }
            return null;
        }).when(processor).processExpiredRejectedVerification(anyLong(), any());

        job.runCleanup();

        verify(processor).processExpiredRejectedVerification(eq(10L), any(Instant.class));
        verify(processor).processExpiredRejectedVerification(eq(20L), any(Instant.class));
        verify(processor).processExpiredRejectedVerification(eq(30L), any(Instant.class));

        assertThat(meterRegistry.counter("media.cleanup.processed", "phase", "phase2_rejected", "status", "success").count()).isEqualTo(2.0);
        assertThat(meterRegistry.counter("media.cleanup.processed", "phase", "phase2_rejected", "status", "failure", "exception", "RuntimeException").count()).isEqualTo(1.0);
    }

    @Test
    void runCleanup_oneItemFailureIsolationInPhase3_doesNotAbortRemainingItems() {
        Pageable pageable = PageRequest.of(0, 50);

        when(mediaFileRepository.findExpiredStagedIds(anyString(), any(), any(), anyInt(), any(Instant.class), eq(pageable)))
                .thenReturn(List.of());
        when(doctorVerificationRepository.findExpiredRejectedIds(any(), any(), anyInt(), any(Instant.class), eq(pageable)))
                .thenReturn(List.of());
        when(mediaFileRepository.findPendingDeleteIds(any(), anyInt(), any(Instant.class), eq(pageable)))
                .thenReturn(List.of(100L, 200L, 300L));

        doAnswer(inv -> {
            Long id = inv.getArgument(0);
            if (Long.valueOf(200L).equals(id)) {
                throw new RuntimeException("Disk error");
            }
            return null;
        }).when(processor).processPendingDeleteMedia(anyLong());

        job.runCleanup();

        verify(processor).processPendingDeleteMedia(100L);
        verify(processor).processPendingDeleteMedia(200L);
        verify(processor).processPendingDeleteMedia(300L);

        assertThat(meterRegistry.counter("media.cleanup.processed", "phase", "phase3_pending_delete", "status", "success").count()).isEqualTo(2.0);
        assertThat(meterRegistry.counter("media.cleanup.processed", "phase", "phase3_pending_delete", "status", "failure", "exception", "RuntimeException").count()).isEqualTo(1.0);
    }
}
