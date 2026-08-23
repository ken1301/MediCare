package com.medicare.backend.features.media.job;

import com.medicare.backend.features.doctorverification.entity.DoctorVerification;
import com.medicare.backend.features.doctorverification.repository.DoctorVerificationRepository;
import com.medicare.backend.features.media.entity.MediaFile;
import com.medicare.backend.features.media.repository.MediaFileRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MediaCleanupRetryServiceTest {

    @Mock
    private MediaFileRepository mediaFileRepository;

    @Mock
    private DoctorVerificationRepository doctorVerificationRepository;

    @InjectMocks
    private MediaCleanupRetryService retryService;

    @Test
    void recordMediaFailureCapsAttemptsAndStoresTimestamp() {
        MediaFile media = MediaFile.builder().cleanupAttempts(4).build();
        Instant attemptedAt = Instant.parse("2026-08-24T01:00:00Z");
        when(mediaFileRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(media));

        int attempts = retryService.recordMediaFailure(7L, attemptedAt, 5);

        assertEquals(5, attempts);
        assertEquals(5, media.getCleanupAttempts());
        assertEquals(attemptedAt, media.getCleanupLastAttemptAt());
        verify(mediaFileRepository).save(media);
    }

    @Test
    void recordVerificationFailureReturnsZeroWhenRecordWasRemoved() {
        when(doctorVerificationRepository.findByIdForUpdate(11L)).thenReturn(Optional.empty());

        int attempts = retryService.recordVerificationFailure(
                11L,
                Instant.parse("2026-08-24T01:00:00Z"),
                5
        );

        assertEquals(0, attempts);
        verify(doctorVerificationRepository, never()).save(any());
    }

    @Test
    void recordVerificationFailureCapsAttempts() {
        DoctorVerification verification = DoctorVerification.builder().cleanupAttempts(5).build();
        when(doctorVerificationRepository.findByIdForUpdate(11L)).thenReturn(Optional.of(verification));

        int attempts = retryService.recordVerificationFailure(
                11L,
                Instant.parse("2026-08-24T01:00:00Z"),
                5
        );

        assertEquals(5, attempts);
        assertEquals(5, verification.getCleanupAttempts());
        verify(doctorVerificationRepository).save(verification);
    }
}