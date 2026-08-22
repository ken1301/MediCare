package com.medicare.backend.features.media.job;

import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.repository.UserRepository;
import com.medicare.backend.features.doctorverification.entity.DoctorVerification;
import com.medicare.backend.features.doctorverification.enums.VerificationStatus;
import com.medicare.backend.features.doctorverification.repository.DoctorVerificationRepository;
import com.medicare.backend.features.media.entity.MediaFile;
import com.medicare.backend.features.media.enums.MediaFileStatus;
import com.medicare.backend.features.media.repository.MediaFileRepository;
import com.medicare.backend.features.media.storage.MediaStorage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class MediaCleanupProcessor {

    private static final Logger log = LoggerFactory.getLogger(MediaCleanupProcessor.class);

    private static final String CATEGORY_DOCTOR_VERIFICATIONS = "doctor-verifications";
    private static final String PURGE_REASON_STAGED_EXPIRED = "STAGED_EXPIRED";
    private static final String PURGE_REASON_REJECTED_VERIFICATION_EXPIRED = "REJECTED_VERIFICATION_EXPIRED";

    private static final Pattern DOCTOR_VERIFICATION_PATH_PATTERN = Pattern.compile(
            "^/media/files/(doctor-verifications/(\\d+)/\\d{4}/(?:0[1-9]|1[0-2])/[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}\\.(?:jpg|jpeg|png|webp))$"
    );

    private final MediaFileRepository mediaFileRepository;
    private final DoctorVerificationRepository doctorVerificationRepository;
    private final UserRepository userRepository;
    private final MediaStorage mediaStorage;

    public MediaCleanupProcessor(
            MediaFileRepository mediaFileRepository,
            DoctorVerificationRepository doctorVerificationRepository,
            UserRepository userRepository,
            MediaStorage mediaStorage
    ) {
        this.mediaFileRepository = mediaFileRepository;
        this.doctorVerificationRepository = doctorVerificationRepository;
        this.userRepository = userRepository;
        this.mediaStorage = mediaStorage;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void processExpiredStaged(Long mediaId, Instant cutoff) {
        Optional<MediaFile> optMedia = mediaFileRepository.findByIdForUpdate(mediaId);
        if (optMedia.isEmpty()) {
            return;
        }

        MediaFile media = optMedia.get();
        if (!CATEGORY_DOCTOR_VERIFICATIONS.equals(media.getCategory())) {
            return;
        }
        if (media.getStatus() != MediaFileStatus.STAGED) {
            return;
        }
        if (media.getCreatedAt() == null || !media.getCreatedAt().isBefore(cutoff)) {
            return;
        }

        Instant now = Instant.now();
        media.setStatus(MediaFileStatus.PENDING_DELETE);
        media.setPurgeReason(PURGE_REASON_STAGED_EXPIRED);
        media.setPurgeRequestedAt(now);
        mediaFileRepository.save(media);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void processExpiredRejectedVerification(Long verificationId, Instant cutoff) {
        // 1. Non-locking snapshot only to obtain userId
        Optional<DoctorVerification> snapshotOpt = doctorVerificationRepository.findById(verificationId);
        if (snapshotOpt.isEmpty()) {
            return;
        }
        DoctorVerification snapshot = snapshotOpt.get();
        if (snapshot.getUser() == null || snapshot.getUser().getId() == null) {
            return;
        }
        Long userId = snapshot.getUser().getId();

        // 2. Lock User using existing findAllByIdInOrderByIdAscForUpdate
        List<User> lockedUsers = userRepository.findAllByIdInOrderByIdAscForUpdate(List.of(userId));
        if (lockedUsers.isEmpty()) {
            return;
        }

        // 3. Lock DoctorVerification by ID
        Optional<DoctorVerification> verificationOpt = doctorVerificationRepository.findByIdForUpdate(verificationId);
        if (verificationOpt.isEmpty()) {
            return;
        }
        DoctorVerification verification = verificationOpt.get();

        // Recheck: same user, REJECTED, non-null documentUrl, updatedAt strictly before cutoff
        if (verification.getUser() == null || !Objects.equals(verification.getUser().getId(), userId)) {
            return;
        }
        if (verification.getStatus() != VerificationStatus.REJECTED) {
            return;
        }
        if (verification.getDocumentUrl() == null || verification.getDocumentUrl().isBlank()) {
            return;
        }
        if (verification.getUpdatedAt() == null || !verification.getUpdatedAt().isBefore(cutoff)) {
            return;
        }

        // Parse only exact /media/files/doctor-verifications/{owner}/{yyyy}/{MM}/{uuid}.{jpg|jpeg|png|webp} relative path
        Matcher matcher = parseVerificationDocumentPath(verification.getDocumentUrl());
        if (matcher == null) {
            return;
        }
        String relativePath = matcher.group(1);
        String ownerStr = matcher.group(2);
        if (!Objects.equals(ownerStr, String.valueOf(userId))) {
            return;
        }

        // Lock MediaFile by relative path
        Optional<MediaFile> mediaOpt = mediaFileRepository.findByRelativePathForUpdate(relativePath);
        if (mediaOpt.isEmpty()) {
            return;
        }
        MediaFile media = mediaOpt.get();

        // Recheck owner/category and COMMITTED
        if (media.getOwner() == null || !Objects.equals(media.getOwner().getId(), userId)) {
            return;
        }
        if (!CATEGORY_DOCTOR_VERIFICATIONS.equals(media.getCategory())) {
            return;
        }
        if (media.getStatus() != MediaFileStatus.COMMITTED) {
            return;
        }

        // Atomically mark asset PENDING_DELETE and null documentUrl/set documentPurgedAt
        Instant now = Instant.now();
        media.setStatus(MediaFileStatus.PENDING_DELETE);
        media.setPurgeReason(PURGE_REASON_REJECTED_VERIFICATION_EXPIRED);
        media.setPurgeRequestedAt(now);
        mediaFileRepository.save(media);

        verification.setDocumentUrl(null);
        verification.setDocumentPurgedAt(now);
        doctorVerificationRepository.save(verification);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void processPendingDeleteMedia(Long mediaId) {
        Optional<MediaFile> snapshotOpt = mediaFileRepository.findById(mediaId);
        if (snapshotOpt.isEmpty() || snapshotOpt.get().getOwner() == null
                || snapshotOpt.get().getOwner().getId() == null) {
            return;
        }

        MediaFile snapshot = snapshotOpt.get();
        Long ownerId = snapshot.getOwner().getId();
        if (userRepository.findAllByIdInOrderByIdAscForUpdate(List.of(ownerId)).isEmpty()) {
            return;
        }

        String expectedSuffix = "/media/files/" + snapshot.getRelativePath();
        DoctorVerification linkedVerification = doctorVerificationRepository
                .findFirstByDocumentUrlEndingWith(expectedSuffix)
                .flatMap(candidate -> doctorVerificationRepository.findByIdForUpdate(candidate.getId()))
                .orElse(null);

        Optional<MediaFile> mediaOpt = mediaFileRepository.findByIdForUpdate(mediaId);
        if (mediaOpt.isEmpty()) {
            return;
        }
        MediaFile media = mediaOpt.get();

        if (media.getStatus() != MediaFileStatus.PENDING_DELETE) {
            return;
        }
        if (media.getOwner() == null || !ownerId.equals(media.getOwner().getId())
                || !Objects.equals(snapshot.getRelativePath(), media.getRelativePath())) {
            return;
        }

        if (linkedVerification != null) {
            if (linkedVerification.getUser() == null
                    || !ownerId.equals(linkedVerification.getUser().getId())
                    || linkedVerification.getDocumentUrl() == null
                    || !linkedVerification.getDocumentUrl().endsWith(expectedSuffix)) {
                return;
            }
            if (linkedVerification.getStatus() == VerificationStatus.PENDING
                    || linkedVerification.getStatus() == VerificationStatus.APPROVED) {
                return;
            }
        }

        try {
            mediaStorage.deleteIfExists(media.getRelativePath());
        } catch (IOException | RuntimeException e) {
            log.error("Failed storage delete for media id={}: exception={}", mediaId, e.getClass().getSimpleName());
            throw new RuntimeException("Storage deletion failed for media ID " + mediaId, e);
        }

        media.setStatus(MediaFileStatus.PURGED);
        media.setPurgedAt(Instant.now());
        mediaFileRepository.save(media);
    }

    private Matcher parseVerificationDocumentPath(String documentUrl) {
        String value = documentUrl.trim();
        if (value.contains("\\") || value.contains("..")) {
            return null;
        }

        URI uri;
        try {
            uri = URI.create(value);
        } catch (IllegalArgumentException ex) {
            return null;
        }

        if (uri.isAbsolute()) {
            String scheme = uri.getScheme();
            if ((!("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme)))
                    || uri.getHost() == null || uri.getHost().isBlank()) {
                return null;
            }
        } else if (!value.startsWith("/")) {
            return null;
        }

        if (uri.getRawQuery() != null || uri.getRawFragment() != null || uri.getRawUserInfo() != null
                || uri.getRawPath() == null || !uri.getRawPath().equals(uri.getPath())) {
            return null;
        }

        Matcher matcher = DOCTOR_VERIFICATION_PATH_PATTERN.matcher(uri.getPath());
        return matcher.matches() ? matcher : null;
    }
}
