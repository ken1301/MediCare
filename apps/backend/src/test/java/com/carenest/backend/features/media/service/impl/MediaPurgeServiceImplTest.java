package com.carenest.backend.features.media.service.impl;

import com.carenest.backend.core.exception.BadRequestException;
import com.carenest.backend.core.exception.ResourceNotFoundException;
import com.carenest.backend.features.auth.entity.User;
import com.carenest.backend.features.auth.enums.Role;
import com.carenest.backend.features.auth.repository.UserRepository;
import com.carenest.backend.features.doctorverification.entity.DoctorVerification;
import com.carenest.backend.features.doctorverification.enums.VerificationStatus;
import com.carenest.backend.features.doctorverification.repository.DoctorVerificationRepository;
import com.carenest.backend.features.media.entity.MediaFile;
import com.carenest.backend.features.media.enums.MediaFileStatus;
import com.carenest.backend.features.media.repository.MediaFileRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MediaPurgeServiceImplTest {

    @Mock
    private MediaFileRepository mediaFileRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private DoctorVerificationRepository doctorVerificationRepository;

    @InjectMocks
    private MediaPurgeServiceImpl mediaPurgeService;

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void ownerCanPurgeStagedAsset() {
        User owner = user(42L, Role.DOCTOR);
        authenticate(owner);

        String relativePath = "doctor-verifications/42/2026/08/550e8400-e29b-41d4-a716-446655440000.png";
        MediaFile stagedFile = MediaFile.builder()
                .owner(owner)
                .category("doctor-verifications")
                .relativePath(relativePath)
                .status(MediaFileStatus.STAGED)
                .build();

        when(mediaFileRepository.findByRelativePath(relativePath)).thenReturn(Optional.of(stagedFile));
        when(userRepository.findAllByIdInOrderByIdAscForUpdate(List.of(42L))).thenReturn(List.of(owner));
        when(doctorVerificationRepository.findFirstByDocumentUrlEndingWith("/media/files/" + relativePath))
                .thenReturn(Optional.empty());
        when(mediaFileRepository.findByRelativePathForUpdate(relativePath)).thenReturn(Optional.of(stagedFile));

        mediaPurgeService.requestPurge(relativePath);

        assertEquals(MediaFileStatus.PENDING_DELETE, stagedFile.getStatus());
        assertEquals("OWNER_REQUESTED", stagedFile.getPurgeReason());
        assertNotNull(stagedFile.getPurgeRequestedAt());
        verify(mediaFileRepository).save(stagedFile);
    }

    @Test
    void adminCanPurgeStagedAsset_withAdminRequestedReason() {
        User owner = user(42L, Role.DOCTOR);
        User admin = user(99L, Role.ADMIN);
        authenticate(admin);

        String relativePath = "doctor-verifications/42/2026/08/550e8400-e29b-41d4-a716-446655440000.png";
        MediaFile stagedFile = MediaFile.builder()
                .owner(owner)
                .category("doctor-verifications")
                .relativePath(relativePath)
                .status(MediaFileStatus.STAGED)
                .build();

        when(mediaFileRepository.findByRelativePath(relativePath)).thenReturn(Optional.of(stagedFile));
        when(userRepository.findAllByIdInOrderByIdAscForUpdate(List.of(42L))).thenReturn(List.of(owner));
        when(doctorVerificationRepository.findFirstByDocumentUrlEndingWith("/media/files/" + relativePath))
                .thenReturn(Optional.empty());
        when(mediaFileRepository.findByRelativePathForUpdate(relativePath)).thenReturn(Optional.of(stagedFile));

        mediaPurgeService.requestPurge(relativePath);

        assertEquals(MediaFileStatus.PENDING_DELETE, stagedFile.getStatus());
        assertEquals("ADMIN_REQUESTED", stagedFile.getPurgeReason());
        assertNotNull(stagedFile.getPurgeRequestedAt());
        verify(mediaFileRepository).save(stagedFile);
    }

    @Test
    void nonOwnerNonAdmin_throwsAccessDeniedException() {
        User owner = user(42L, Role.DOCTOR);
        User otherUser = user(88L, Role.USER);
        authenticate(otherUser);

        String relativePath = "doctor-verifications/42/2026/08/550e8400-e29b-41d4-a716-446655440000.png";
        MediaFile file = MediaFile.builder()
                .owner(owner)
                .category("doctor-verifications")
                .relativePath(relativePath)
                .status(MediaFileStatus.STAGED)
                .build();

        when(mediaFileRepository.findByRelativePath(relativePath)).thenReturn(Optional.of(file));
        when(userRepository.findAllByIdInOrderByIdAscForUpdate(List.of(42L))).thenReturn(List.of(owner));
        when(doctorVerificationRepository.findFirstByDocumentUrlEndingWith("/media/files/" + relativePath))
                .thenReturn(Optional.empty());
        when(mediaFileRepository.findByRelativePathForUpdate(relativePath)).thenReturn(Optional.of(file));

        assertThrows(AccessDeniedException.class, () -> mediaPurgeService.requestPurge(relativePath));
        verify(mediaFileRepository, never()).save(any());
    }

    @Test
    void unauthenticated_throwsAccessDeniedException() {
        SecurityContextHolder.clearContext();
        String relativePath = "doctor-verifications/42/2026/08/550e8400-e29b-41d4-a716-446655440000.png";

        assertThrows(AccessDeniedException.class, () -> mediaPurgeService.requestPurge(relativePath));
    }

    @Test
    void strictLockOrder_userThenVerificationThenMediaFile() {
        User owner = user(42L, Role.DOCTOR);
        authenticate(owner);

        String relativePath = "doctor-verifications/42/2026/08/550e8400-e29b-41d4-a716-446655440000.png";
        MediaFile mediaFile = MediaFile.builder()
                .owner(owner)
                .category("doctor-verifications")
                .relativePath(relativePath)
                .status(MediaFileStatus.COMMITTED)
                .build();

        DoctorVerification verification = new DoctorVerification();
        verification.setId(10L);
        verification.setUser(owner);
        verification.setStatus(VerificationStatus.REJECTED);
        verification.setDocumentUrl("http://localhost:8080/media/files/" + relativePath);

        when(mediaFileRepository.findByRelativePath(relativePath)).thenReturn(Optional.of(mediaFile));
        when(userRepository.findAllByIdInOrderByIdAscForUpdate(List.of(42L))).thenReturn(List.of(owner));
        when(doctorVerificationRepository.findFirstByDocumentUrlEndingWith("/media/files/" + relativePath))
                .thenReturn(Optional.of(verification));
        when(doctorVerificationRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(verification));
        when(mediaFileRepository.findByRelativePathForUpdate(relativePath)).thenReturn(Optional.of(mediaFile));

        mediaPurgeService.requestPurge(relativePath);

        InOrder inOrder = inOrder(mediaFileRepository, userRepository, doctorVerificationRepository);
        inOrder.verify(mediaFileRepository).findByRelativePath(relativePath);
        inOrder.verify(userRepository).findAllByIdInOrderByIdAscForUpdate(List.of(42L));
        inOrder.verify(doctorVerificationRepository).findFirstByDocumentUrlEndingWith("/media/files/" + relativePath);
        inOrder.verify(doctorVerificationRepository).findByIdForUpdate(10L);
        inOrder.verify(mediaFileRepository).findByRelativePathForUpdate(relativePath);
    }

    @Test
    void committed_withPendingVerification_throwsBadRequestException() {
        User owner = user(42L, Role.DOCTOR);
        authenticate(owner);

        String relativePath = "doctor-verifications/42/2026/08/550e8400-e29b-41d4-a716-446655440000.png";
        MediaFile mediaFile = MediaFile.builder()
                .owner(owner)
                .category("doctor-verifications")
                .relativePath(relativePath)
                .status(MediaFileStatus.COMMITTED)
                .build();

        DoctorVerification verification = new DoctorVerification();
        verification.setId(10L);
        verification.setUser(owner);
        verification.setStatus(VerificationStatus.PENDING);
        verification.setDocumentUrl("http://localhost:8080/media/files/" + relativePath);

        when(mediaFileRepository.findByRelativePath(relativePath)).thenReturn(Optional.of(mediaFile));
        when(userRepository.findAllByIdInOrderByIdAscForUpdate(List.of(42L))).thenReturn(List.of(owner));
        when(doctorVerificationRepository.findFirstByDocumentUrlEndingWith("/media/files/" + relativePath))
                .thenReturn(Optional.of(verification));
        when(doctorVerificationRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(verification));
        when(mediaFileRepository.findByRelativePathForUpdate(relativePath)).thenReturn(Optional.of(mediaFile));

        assertThrows(BadRequestException.class, () -> mediaPurgeService.requestPurge(relativePath));
        verify(mediaFileRepository, never()).save(any());
        verify(doctorVerificationRepository, never()).save(any());
    }

    @Test
    void pendingDelete_withPendingVerification_isStillProtected() {
        User owner = user(42L, Role.DOCTOR);
        authenticate(owner);

        String relativePath = "doctor-verifications/42/2026/08/550e8400-e29b-41d4-a716-446655440000.png";
        MediaFile mediaFile = MediaFile.builder()
                .owner(owner)
                .category("doctor-verifications")
                .relativePath(relativePath)
                .status(MediaFileStatus.PENDING_DELETE)
                .build();
        DoctorVerification verification = new DoctorVerification();
        verification.setId(10L);
        verification.setUser(owner);
        verification.setStatus(VerificationStatus.PENDING);
        verification.setDocumentUrl("http://localhost:8080/media/files/" + relativePath);

        when(mediaFileRepository.findByRelativePath(relativePath)).thenReturn(Optional.of(mediaFile));
        when(userRepository.findAllByIdInOrderByIdAscForUpdate(List.of(42L))).thenReturn(List.of(owner));
        when(doctorVerificationRepository.findFirstByDocumentUrlEndingWith("/media/files/" + relativePath))
                .thenReturn(Optional.of(verification));
        when(doctorVerificationRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(verification));
        when(mediaFileRepository.findByRelativePathForUpdate(relativePath)).thenReturn(Optional.of(mediaFile));

        assertThrows(BadRequestException.class, () -> mediaPurgeService.requestPurge(relativePath));
        verify(mediaFileRepository, never()).save(any());
    }

    @Test
    void committed_withApprovedVerification_throwsBadRequestException() {
        User owner = user(42L, Role.DOCTOR);
        User admin = user(99L, Role.ADMIN);
        authenticate(admin);

        String relativePath = "doctor-verifications/42/2026/08/550e8400-e29b-41d4-a716-446655440000.png";
        MediaFile mediaFile = MediaFile.builder()
                .owner(owner)
                .category("doctor-verifications")
                .relativePath(relativePath)
                .status(MediaFileStatus.COMMITTED)
                .build();

        DoctorVerification verification = new DoctorVerification();
        verification.setId(10L);
        verification.setUser(owner);
        verification.setStatus(VerificationStatus.APPROVED);
        verification.setDocumentUrl("http://localhost:8080/media/files/" + relativePath);

        when(mediaFileRepository.findByRelativePath(relativePath)).thenReturn(Optional.of(mediaFile));
        when(userRepository.findAllByIdInOrderByIdAscForUpdate(List.of(42L))).thenReturn(List.of(owner));
        when(doctorVerificationRepository.findFirstByDocumentUrlEndingWith("/media/files/" + relativePath))
                .thenReturn(Optional.of(verification));
        when(doctorVerificationRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(verification));
        when(mediaFileRepository.findByRelativePathForUpdate(relativePath)).thenReturn(Optional.of(mediaFile));

        assertThrows(BadRequestException.class, () -> mediaPurgeService.requestPurge(relativePath));
        verify(mediaFileRepository, never()).save(any());
        verify(doctorVerificationRepository, never()).save(any());
    }

    @Test
    void committed_withRejectedVerification_atomicallyNullsDocUrlAndQueuesPurge() {
        User owner = user(42L, Role.DOCTOR);
        authenticate(owner);

        String relativePath = "doctor-verifications/42/2026/08/550e8400-e29b-41d4-a716-446655440000.png";
        MediaFile mediaFile = MediaFile.builder()
                .owner(owner)
                .category("doctor-verifications")
                .relativePath(relativePath)
                .status(MediaFileStatus.COMMITTED)
                .build();

        DoctorVerification verification = new DoctorVerification();
        verification.setId(10L);
        verification.setUser(owner);
        verification.setStatus(VerificationStatus.REJECTED);
        verification.setDocumentUrl("http://localhost:8080/media/files/" + relativePath);

        when(mediaFileRepository.findByRelativePath(relativePath)).thenReturn(Optional.of(mediaFile));
        when(userRepository.findAllByIdInOrderByIdAscForUpdate(List.of(42L))).thenReturn(List.of(owner));
        when(doctorVerificationRepository.findFirstByDocumentUrlEndingWith("/media/files/" + relativePath))
                .thenReturn(Optional.of(verification));
        when(doctorVerificationRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(verification));
        when(mediaFileRepository.findByRelativePathForUpdate(relativePath)).thenReturn(Optional.of(mediaFile));

        mediaPurgeService.requestPurge(relativePath);

        assertNull(verification.getDocumentUrl());
        assertNotNull(verification.getDocumentPurgedAt());
        verify(doctorVerificationRepository).save(verification);

        assertEquals(MediaFileStatus.PENDING_DELETE, mediaFile.getStatus());
        assertEquals("OWNER_REQUESTED", mediaFile.getPurgeReason());
        assertNotNull(mediaFile.getPurgeRequestedAt());
        verify(mediaFileRepository).save(mediaFile);
    }

    @Test
    void unlinkedCommitted_queuesPurge() {
        User owner = user(42L, Role.DOCTOR);
        authenticate(owner);

        String relativePath = "doctor-verifications/42/2026/08/550e8400-e29b-41d4-a716-446655440000.png";
        MediaFile mediaFile = MediaFile.builder()
                .owner(owner)
                .category("doctor-verifications")
                .relativePath(relativePath)
                .status(MediaFileStatus.COMMITTED)
                .build();

        when(mediaFileRepository.findByRelativePath(relativePath)).thenReturn(Optional.of(mediaFile));
        when(userRepository.findAllByIdInOrderByIdAscForUpdate(List.of(42L))).thenReturn(List.of(owner));
        when(doctorVerificationRepository.findFirstByDocumentUrlEndingWith("/media/files/" + relativePath))
                .thenReturn(Optional.empty());
        when(mediaFileRepository.findByRelativePathForUpdate(relativePath)).thenReturn(Optional.of(mediaFile));

        mediaPurgeService.requestPurge(relativePath);

        assertEquals(MediaFileStatus.PENDING_DELETE, mediaFile.getStatus());
        assertEquals("OWNER_REQUESTED", mediaFile.getPurgeReason());
        assertNotNull(mediaFile.getPurgeRequestedAt());
        verify(mediaFileRepository).save(mediaFile);
    }

    @Test
    void idempotentStatuses_pendingDeleteAndPurgedDoNotSave() {
        User owner = user(42L, Role.DOCTOR);
        authenticate(owner);

        String relativePath = "doctor-verifications/42/2026/08/550e8400-e29b-41d4-a716-446655440000.png";

        // 1. PENDING_DELETE
        MediaFile pendingDeleteFile = MediaFile.builder()
                .owner(owner)
                .category("doctor-verifications")
                .relativePath(relativePath)
                .status(MediaFileStatus.PENDING_DELETE)
                .build();

        when(mediaFileRepository.findByRelativePath(relativePath)).thenReturn(Optional.of(pendingDeleteFile));
        when(userRepository.findAllByIdInOrderByIdAscForUpdate(List.of(42L))).thenReturn(List.of(owner));
        when(doctorVerificationRepository.findFirstByDocumentUrlEndingWith("/media/files/" + relativePath))
                .thenReturn(Optional.empty());
        when(mediaFileRepository.findByRelativePathForUpdate(relativePath)).thenReturn(Optional.of(pendingDeleteFile));

        assertDoesNotThrow(() -> mediaPurgeService.requestPurge(relativePath));
        verify(mediaFileRepository, never()).save(any());

        // 2. PURGED
        MediaFile purgedFile = MediaFile.builder()
                .owner(owner)
                .category("doctor-verifications")
                .relativePath(relativePath)
                .status(MediaFileStatus.PURGED)
                .build();

        when(mediaFileRepository.findByRelativePath(relativePath)).thenReturn(Optional.of(purgedFile));
        when(mediaFileRepository.findByRelativePathForUpdate(relativePath)).thenReturn(Optional.of(purgedFile));

        assertDoesNotThrow(() -> mediaPurgeService.requestPurge(relativePath));
        verify(mediaFileRepository, never()).save(any());
    }

    @Test
    void malformedPaths_throwBadRequestException() {
        authenticate(user(42L, Role.DOCTOR));

        // null / empty
        assertThrows(BadRequestException.class, () -> mediaPurgeService.requestPurge(null));
        assertThrows(BadRequestException.class, () -> mediaPurgeService.requestPurge(""));
        assertThrows(BadRequestException.class, () -> mediaPurgeService.requestPurge("   "));

        // path traversal
        assertThrows(BadRequestException.class, () -> mediaPurgeService.requestPurge("doctor-verifications/42/../../secret.png"));

        // backslash
        assertThrows(BadRequestException.class, () -> mediaPurgeService.requestPurge("doctor-verifications\\42\\2026\\08\\550e8400-e29b-41d4-a716-446655440000.png"));

        // encoded characters
        assertThrows(BadRequestException.class, () -> mediaPurgeService.requestPurge("doctor-verifications/42/%2e%2e/550e8400-e29b-41d4-a716-446655440000.png"));
        assertThrows(BadRequestException.class, () -> mediaPurgeService.requestPurge("doctor-verifications%2f42%2f2026%2f08%2ffile.png"));

        // query params
        assertThrows(BadRequestException.class, () -> mediaPurgeService.requestPurge("doctor-verifications/42/2026/08/550e8400-e29b-41d4-a716-446655440000.png?param=1"));

        // fragment
        assertThrows(BadRequestException.class, () -> mediaPurgeService.requestPurge("doctor-verifications/42/2026/08/550e8400-e29b-41d4-a716-446655440000.png#hash"));

        // absolute / leading slash
        assertThrows(BadRequestException.class, () -> mediaPurgeService.requestPurge("/doctor-verifications/42/2026/08/550e8400-e29b-41d4-a716-446655440000.png"));

        // wrong category (article media)
        assertThrows(BadRequestException.class, () -> mediaPurgeService.requestPurge("articles/42/2026/08/550e8400-e29b-41d4-a716-446655440000.png"));

        // invalid month
        assertThrows(BadRequestException.class, () -> mediaPurgeService.requestPurge("doctor-verifications/42/2026/00/550e8400-e29b-41d4-a716-446655440000.png"));
        assertThrows(BadRequestException.class, () -> mediaPurgeService.requestPurge("doctor-verifications/42/2026/13/550e8400-e29b-41d4-a716-446655440000.png"));

        // non-uuid
        assertThrows(BadRequestException.class, () -> mediaPurgeService.requestPurge("doctor-verifications/42/2026/08/not-a-uuid.png"));

        // invalid extension
        assertThrows(BadRequestException.class, () -> mediaPurgeService.requestPurge("doctor-verifications/42/2026/08/550e8400-e29b-41d4-a716-446655440000.pdf"));
    }

    @Test
    void pathOwnerMismatch_throwsBadRequestException() {
        User ownerInDb = user(99L, Role.DOCTOR);
        authenticate(ownerInDb);

        // Path has owner 42, but DB record has owner 99
        String relativePath = "doctor-verifications/42/2026/08/550e8400-e29b-41d4-a716-446655440000.png";
        MediaFile mediaFile = MediaFile.builder()
                .owner(ownerInDb)
                .category("doctor-verifications")
                .relativePath(relativePath)
                .status(MediaFileStatus.STAGED)
                .build();

        when(mediaFileRepository.findByRelativePath(relativePath)).thenReturn(Optional.of(mediaFile));
        when(userRepository.findAllByIdInOrderByIdAscForUpdate(List.of(99L))).thenReturn(List.of(ownerInDb));
        when(doctorVerificationRepository.findFirstByDocumentUrlEndingWith("/media/files/" + relativePath))
                .thenReturn(Optional.empty());
        when(mediaFileRepository.findByRelativePathForUpdate(relativePath)).thenReturn(Optional.of(mediaFile));

        assertThrows(BadRequestException.class, () -> mediaPurgeService.requestPurge(relativePath));
    }

    @Test
    void wrongCategoryInMediaFile_throwsBadRequestException() {
        User owner = user(42L, Role.DOCTOR);
        authenticate(owner);

        String relativePath = "doctor-verifications/42/2026/08/550e8400-e29b-41d4-a716-446655440000.png";
        MediaFile mediaFile = MediaFile.builder()
                .owner(owner)
                .category("articles")
                .relativePath(relativePath)
                .status(MediaFileStatus.STAGED)
                .build();

        when(mediaFileRepository.findByRelativePath(relativePath)).thenReturn(Optional.of(mediaFile));
        when(userRepository.findAllByIdInOrderByIdAscForUpdate(List.of(42L))).thenReturn(List.of(owner));
        when(doctorVerificationRepository.findFirstByDocumentUrlEndingWith("/media/files/" + relativePath))
                .thenReturn(Optional.empty());
        when(mediaFileRepository.findByRelativePathForUpdate(relativePath)).thenReturn(Optional.of(mediaFile));

        assertThrows(BadRequestException.class, () -> mediaPurgeService.requestPurge(relativePath));
    }

    @Test
    void missingMediaFileSnapshot_throwsResourceNotFoundException() {
        authenticate(user(42L, Role.DOCTOR));

        String relativePath = "doctor-verifications/42/2026/08/550e8400-e29b-41d4-a716-446655440000.png";
        when(mediaFileRepository.findByRelativePath(relativePath)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> mediaPurgeService.requestPurge(relativePath));
    }

    private void authenticate(User user) {
        var authentication = new UsernamePasswordAuthenticationToken(
                user, "n/a", user.getAuthorities());
        SecurityContextHolder.getContext().setAuthentication(authentication);
    }

    private User user(Long id, Role role) {
        User user = User.builder()
                .email(id + "@example.com")
                .fullName("Test User")
                .role(role)
                .build();
        user.setId(id);
        return user;
    }
}
