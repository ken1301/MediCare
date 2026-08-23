package com.medicare.backend.features.media.job;

import com.medicare.backend.features.doctorverification.entity.DoctorVerification;
import com.medicare.backend.features.doctorverification.repository.DoctorVerificationRepository;
import com.medicare.backend.features.media.entity.MediaFile;
import com.medicare.backend.features.media.repository.MediaFileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
@RequiredArgsConstructor
public class MediaCleanupRetryService {

    private final MediaFileRepository mediaFileRepository;
    private final DoctorVerificationRepository doctorVerificationRepository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int recordMediaFailure(Long mediaId, Instant attemptedAt, int maxAttempts) {
        return mediaFileRepository.findByIdForUpdate(mediaId)
                .map(media -> {
                    media.setCleanupAttempts(Math.min(maxAttempts, media.getCleanupAttempts() + 1));
                    media.setCleanupLastAttemptAt(attemptedAt);
                    mediaFileRepository.save(media);
                    return media.getCleanupAttempts();
                })
                .orElse(0);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int recordVerificationFailure(Long verificationId, Instant attemptedAt, int maxAttempts) {
        return doctorVerificationRepository.findByIdForUpdate(verificationId)
                .map(verification -> {
                    verification.setCleanupAttempts(Math.min(maxAttempts, verification.getCleanupAttempts() + 1));
                    verification.setCleanupLastAttemptAt(attemptedAt);
                    doctorVerificationRepository.save(verification);
                    return verification.getCleanupAttempts();
                })
                .orElse(0);
    }
}