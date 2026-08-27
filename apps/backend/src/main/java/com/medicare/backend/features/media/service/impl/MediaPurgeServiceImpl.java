package com.medicare.backend.features.media.service.impl;

import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.core.exception.ResourceNotFoundException;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.auth.repository.UserRepository;
import com.medicare.backend.features.doctorverification.entity.DoctorVerification;
import com.medicare.backend.features.doctorverification.enums.VerificationStatus;
import com.medicare.backend.features.doctorverification.repository.DoctorVerificationRepository;
import com.medicare.backend.features.media.entity.MediaFile;
import com.medicare.backend.features.media.enums.MediaFileStatus;
import com.medicare.backend.features.media.repository.MediaFileRepository;
import com.medicare.backend.features.media.service.MediaPurgeService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class MediaPurgeServiceImpl implements MediaPurgeService {

    private static final Pattern VALID_PATH_PATTERN = Pattern.compile(
            "^doctor-verifications/(\\d+)/(\\d{4})/(0[1-9]|1[0-2])/([0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12})\\.(jpg|jpeg|png|webp)$"
    );

    private final MediaFileRepository mediaFileRepository;
    private final UserRepository userRepository;
    private final DoctorVerificationRepository doctorVerificationRepository;

    @Override
    @Transactional
    public void requestPurge(String relativePath) {
        if (relativePath == null || relativePath.isBlank()) {
            throw BadRequestException.internal("Invalid media path");
        }
        if (relativePath.contains("\\") || relativePath.contains("..") || relativePath.contains("%")
                || relativePath.contains("?") || relativePath.contains("#") || relativePath.contains(":")
                || relativePath.startsWith("/")) {
            throw BadRequestException.internal("Invalid media path");
        }

        Matcher matcher = VALID_PATH_PATTERN.matcher(relativePath);
        if (!matcher.matches()) {
            throw BadRequestException.internal("Invalid media path");
        }

        Long pathOwnerId;
        try {
            pathOwnerId = Long.parseLong(matcher.group(1));
        } catch (NumberFormatException e) {
            throw BadRequestException.internal("Invalid media path");
        }

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || !(auth.getPrincipal() instanceof User requester)) {
            throw new AccessDeniedException("Unauthorized");
        }

        // 1. Read MediaFile snapshot by exact relativePath only to discover immutable DB owner id
        MediaFile snapshot = mediaFileRepository.findByRelativePath(relativePath)
                .orElseThrow(() -> new ResourceNotFoundException("Media file not found"));

        if (snapshot.getOwner() == null || snapshot.getOwner().getId() == null) {
            throw BadRequestException.internal("Media file has no owner");
        }
        Long dbOwnerId = snapshot.getOwner().getId();

        // 2. Lock owner User with existing findAllByIdInOrderByIdAscForUpdate
        List<User> lockedUsers = userRepository.findAllByIdInOrderByIdAscForUpdate(List.of(dbOwnerId));
        if (lockedUsers == null || lockedUsers.isEmpty()) {
            throw new ResourceNotFoundException("Owner not found");
        }
        User lockedOwner = lockedUsers.get(0);

        // 3. Discover linked DoctorVerification by exact URL suffix, lock linked verification by existing findByIdForUpdate
        String urlSuffix = "/media/files/" + relativePath;
        Optional<DoctorVerification> linkedVerificationSnapshot = doctorVerificationRepository.findFirstByDocumentUrlEndingWith(urlSuffix);
        DoctorVerification lockedVerification = null;
        if (linkedVerificationSnapshot.isPresent()) {
            lockedVerification = doctorVerificationRepository.findByIdForUpdate(linkedVerificationSnapshot.get().getId())
                    .orElseThrow(() -> new ResourceNotFoundException("Linked verification not found"));
        }

        // 4. Lock MediaFile by relativePath
        MediaFile lockedMediaFile = mediaFileRepository.findByRelativePathForUpdate(relativePath)
                .orElseThrow(() -> new ResourceNotFoundException("Media file not found"));

        // Recheck all identities/category/path/status under locks
        if (!"doctor-verifications".equals(lockedMediaFile.getCategory())) {
            throw new BadRequestException("Invalid media category");
        }
        if (!relativePath.equals(lockedMediaFile.getRelativePath())) {
            throw BadRequestException.internal("Invalid media path");
        }
        if (lockedMediaFile.getOwner() == null || !pathOwnerId.equals(lockedMediaFile.getOwner().getId())) {
            throw BadRequestException.internal("Path owner mismatch");
        }
        if (!lockedOwner.getId().equals(lockedMediaFile.getOwner().getId())) {
            throw BadRequestException.internal("Owner mismatch");
        }

        if (lockedVerification != null) {
            if (lockedVerification.getUser() == null
                    || !dbOwnerId.equals(lockedVerification.getUser().getId())
                    || lockedVerification.getDocumentUrl() == null
                    || !lockedVerification.getDocumentUrl().endsWith(urlSuffix)) {
                throw BadRequestException.internal("Linked verification mismatch");
            }
            if (lockedVerification.getStatus() == VerificationStatus.PENDING
                    || lockedVerification.getStatus() == VerificationStatus.APPROVED) {
                throw BadRequestException.internal("Cannot purge media linked to pending or approved verification");
            }
        }

        boolean isAdmin = requester.getRole() == Role.ADMIN;
        boolean isOwner = Objects.equals(requester.getId(), lockedMediaFile.getOwner().getId());
        if (!isAdmin && !isOwner) {
            throw new AccessDeniedException("Access denied");
        }

        String reason = isAdmin ? "ADMIN_REQUESTED" : "OWNER_REQUESTED";
        Instant now = Instant.now();

        if (lockedVerification != null && lockedVerification.getStatus() == VerificationStatus.REJECTED) {
            lockedVerification.setDocumentUrl(null);
            lockedVerification.setDocumentPurgedAt(now);
            doctorVerificationRepository.save(lockedVerification);

            if (lockedMediaFile.getStatus() == MediaFileStatus.STAGED
                    || lockedMediaFile.getStatus() == MediaFileStatus.COMMITTED) {
                queuePurge(lockedMediaFile, reason, now);
            } else if (lockedMediaFile.getStatus() != MediaFileStatus.PENDING_DELETE
                    && lockedMediaFile.getStatus() != MediaFileStatus.PURGED) {
                throw BadRequestException.internal("Invalid media status for purge");
            }
            return;
        }

        if (lockedMediaFile.getStatus() == MediaFileStatus.PENDING_DELETE
                || lockedMediaFile.getStatus() == MediaFileStatus.PURGED) {
            return;
        }

        if (lockedMediaFile.getStatus() == MediaFileStatus.STAGED
                || lockedMediaFile.getStatus() == MediaFileStatus.COMMITTED) {
            queuePurge(lockedMediaFile, reason, now);
            return;
        }

        throw BadRequestException.internal("Invalid media status for purge");
    }

    private void queuePurge(MediaFile mediaFile, String reason, Instant requestedAt) {
        mediaFile.setStatus(MediaFileStatus.PENDING_DELETE);
        mediaFile.setPurgeReason(reason);
        mediaFile.setPurgeRequestedAt(requestedAt);
        mediaFileRepository.save(mediaFile);
    }
}
