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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MediaCleanupProcessorTest {

    @Mock
    private MediaFileRepository mediaFileRepository;

    @Mock
    private DoctorVerificationRepository doctorVerificationRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private MediaStorage mediaStorage;

    @InjectMocks
    private MediaCleanupProcessor processor;

    private User user;

    @BeforeEach
    void setUp() {
        user = new User();
        ReflectionTestUtils.setField(user, "id", 1L);
    }

    @Nested
    @DisplayName("Phase 1: Expired STAGED Doctor Verifications")
    class Phase1Tests {

        @Test
        void processExpiredStaged_validExpiredStaged_marksPendingDelete() {
            MediaFile media = new MediaFile();
            ReflectionTestUtils.setField(media, "id", 100L);
            ReflectionTestUtils.setField(media, "category", "doctor-verifications");
            ReflectionTestUtils.setField(media, "status", MediaFileStatus.STAGED);
            ReflectionTestUtils.setField(media, "createdAt", Instant.now().minus(48, ChronoUnit.HOURS));

            when(mediaFileRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(media));

            Instant cutoff = Instant.now().minus(24, ChronoUnit.HOURS);
            processor.processExpiredStaged(100L, cutoff);

            assertThat(media.getStatus()).isEqualTo(MediaFileStatus.PENDING_DELETE);
            assertThat(media.getPurgeReason()).isEqualTo("STAGED_EXPIRED");
            assertThat(media.getPurgeRequestedAt()).isNotNull();
            verify(mediaFileRepository).save(media);
        }

        @Test
        void processExpiredStaged_notExpired_doesNothing() {
            MediaFile media = new MediaFile();
            ReflectionTestUtils.setField(media, "id", 100L);
            ReflectionTestUtils.setField(media, "category", "doctor-verifications");
            ReflectionTestUtils.setField(media, "status", MediaFileStatus.STAGED);
            ReflectionTestUtils.setField(media, "createdAt", Instant.now().minus(2, ChronoUnit.HOURS));

            when(mediaFileRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(media));

            Instant cutoff = Instant.now().minus(24, ChronoUnit.HOURS);
            processor.processExpiredStaged(100L, cutoff);

            assertThat(media.getStatus()).isEqualTo(MediaFileStatus.STAGED);
            verify(mediaFileRepository, never()).save(any());
        }

        @Test
        void processExpiredStaged_wrongCategory_doesNothing() {
            MediaFile media = new MediaFile();
            ReflectionTestUtils.setField(media, "id", 100L);
            ReflectionTestUtils.setField(media, "category", "chat-attachments");
            ReflectionTestUtils.setField(media, "status", MediaFileStatus.STAGED);
            ReflectionTestUtils.setField(media, "createdAt", Instant.now().minus(48, ChronoUnit.HOURS));

            when(mediaFileRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(media));

            Instant cutoff = Instant.now().minus(24, ChronoUnit.HOURS);
            processor.processExpiredStaged(100L, cutoff);

            assertThat(media.getStatus()).isEqualTo(MediaFileStatus.STAGED);
            verify(mediaFileRepository, never()).save(any());
        }

        @Test
        void processExpiredStaged_alreadyCommitted_doesNothing() {
            MediaFile media = new MediaFile();
            ReflectionTestUtils.setField(media, "id", 100L);
            ReflectionTestUtils.setField(media, "category", "doctor-verifications");
            ReflectionTestUtils.setField(media, "status", MediaFileStatus.COMMITTED);
            ReflectionTestUtils.setField(media, "createdAt", Instant.now().minus(48, ChronoUnit.HOURS));

            when(mediaFileRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(media));

            Instant cutoff = Instant.now().minus(24, ChronoUnit.HOURS);
            processor.processExpiredStaged(100L, cutoff);

            assertThat(media.getStatus()).isEqualTo(MediaFileStatus.COMMITTED);
            verify(mediaFileRepository, never()).save(any());
        }

        @Test
        void processExpiredStaged_missingRecord_doesNothing() {
            when(mediaFileRepository.findByIdForUpdate(999L)).thenReturn(Optional.empty());

            processor.processExpiredStaged(999L, Instant.now());

            verify(mediaFileRepository, never()).save(any());
        }
    }

    @Nested
    @DisplayName("Phase 2: Expired REJECTED Doctor Verification Documents")
    class Phase2Tests {

        private final String validUrl = "http://localhost:8080/media/files/doctor-verifications/1/2026/08/550e8400-e29b-41d4-a716-446655440000.jpg";
        private final String validRelativePath = "doctor-verifications/1/2026/08/550e8400-e29b-41d4-a716-446655440000.jpg";

        @Test
        void processExpiredRejectedVerification_validEligible_strictlyFollowsLockOrderAndMarksPendingDelete() {
            DoctorVerification snapshot = new DoctorVerification();
            ReflectionTestUtils.setField(snapshot, "id", 50L);
            ReflectionTestUtils.setField(snapshot, "user", user);

            DoctorVerification lockedVerification = new DoctorVerification();
            ReflectionTestUtils.setField(lockedVerification, "id", 50L);
            ReflectionTestUtils.setField(lockedVerification, "user", user);
            ReflectionTestUtils.setField(lockedVerification, "status", VerificationStatus.REJECTED);
            ReflectionTestUtils.setField(lockedVerification, "documentUrl", validUrl);
            ReflectionTestUtils.setField(lockedVerification, "updatedAt", Instant.now().minus(40, ChronoUnit.DAYS));

            MediaFile media = new MediaFile();
            ReflectionTestUtils.setField(media, "id", 200L);
            ReflectionTestUtils.setField(media, "owner", user);
            ReflectionTestUtils.setField(media, "category", "doctor-verifications");
            ReflectionTestUtils.setField(media, "status", MediaFileStatus.COMMITTED);
            ReflectionTestUtils.setField(media, "relativePath", validRelativePath);

            when(doctorVerificationRepository.findById(50L)).thenReturn(Optional.of(snapshot));
            when(userRepository.findAllByIdInOrderByIdAscForUpdate(List.of(1L))).thenReturn(List.of(user));
            when(doctorVerificationRepository.findByIdForUpdate(50L)).thenReturn(Optional.of(lockedVerification));
            when(mediaFileRepository.findByRelativePathForUpdate(validRelativePath)).thenReturn(Optional.of(media));

            Instant cutoff = Instant.now().minus(30, ChronoUnit.DAYS);
            processor.processExpiredRejectedVerification(50L, cutoff);

            // Strict lock order verification: snapshot -> lock user -> lock verification -> lock media
            InOrder inOrder = inOrder(doctorVerificationRepository, userRepository, mediaFileRepository);
            inOrder.verify(doctorVerificationRepository).findById(50L);
            inOrder.verify(userRepository).findAllByIdInOrderByIdAscForUpdate(List.of(1L));
            inOrder.verify(doctorVerificationRepository).findByIdForUpdate(50L);
            inOrder.verify(mediaFileRepository).findByRelativePathForUpdate(validRelativePath);

            assertThat(media.getStatus()).isEqualTo(MediaFileStatus.PENDING_DELETE);
            assertThat(media.getPurgeReason()).isEqualTo("REJECTED_VERIFICATION_EXPIRED");
            assertThat(media.getPurgeRequestedAt()).isNotNull();
            assertThat(lockedVerification.getDocumentUrl()).isNull();
            assertThat(lockedVerification.getDocumentPurgedAt()).isNotNull();

            verify(mediaFileRepository).save(media);
            verify(doctorVerificationRepository).save(lockedVerification);
        }

        @Test
        void processExpiredRejectedVerification_statusPendingOrApproved_protectsDocument() {
            DoctorVerification snapshot = new DoctorVerification();
            ReflectionTestUtils.setField(snapshot, "id", 50L);
            ReflectionTestUtils.setField(snapshot, "user", user);

            DoctorVerification lockedVerification = new DoctorVerification();
            ReflectionTestUtils.setField(lockedVerification, "id", 50L);
            ReflectionTestUtils.setField(lockedVerification, "user", user);
            ReflectionTestUtils.setField(lockedVerification, "status", VerificationStatus.APPROVED);
            ReflectionTestUtils.setField(lockedVerification, "documentUrl", validUrl);
            ReflectionTestUtils.setField(lockedVerification, "updatedAt", Instant.now().minus(40, ChronoUnit.DAYS));

            when(doctorVerificationRepository.findById(50L)).thenReturn(Optional.of(snapshot));
            when(userRepository.findAllByIdInOrderByIdAscForUpdate(List.of(1L))).thenReturn(List.of(user));
            when(doctorVerificationRepository.findByIdForUpdate(50L)).thenReturn(Optional.of(lockedVerification));

            Instant cutoff = Instant.now().minus(30, ChronoUnit.DAYS);
            processor.processExpiredRejectedVerification(50L, cutoff);

            assertThat(lockedVerification.getDocumentUrl()).isEqualTo(validUrl);
            verify(mediaFileRepository, never()).findByRelativePathForUpdate(any());
            verify(doctorVerificationRepository, never()).save(any());
        }

        @Test
        void processExpiredRejectedVerification_recentlyRejected_doesNothing() {
            DoctorVerification snapshot = new DoctorVerification();
            ReflectionTestUtils.setField(snapshot, "id", 50L);
            ReflectionTestUtils.setField(snapshot, "user", user);

            DoctorVerification lockedVerification = new DoctorVerification();
            ReflectionTestUtils.setField(lockedVerification, "id", 50L);
            ReflectionTestUtils.setField(lockedVerification, "user", user);
            ReflectionTestUtils.setField(lockedVerification, "status", VerificationStatus.REJECTED);
            ReflectionTestUtils.setField(lockedVerification, "documentUrl", validUrl);
            ReflectionTestUtils.setField(lockedVerification, "updatedAt", Instant.now().minus(5, ChronoUnit.DAYS));

            when(doctorVerificationRepository.findById(50L)).thenReturn(Optional.of(snapshot));
            when(userRepository.findAllByIdInOrderByIdAscForUpdate(List.of(1L))).thenReturn(List.of(user));
            when(doctorVerificationRepository.findByIdForUpdate(50L)).thenReturn(Optional.of(lockedVerification));

            Instant cutoff = Instant.now().minus(30, ChronoUnit.DAYS);
            processor.processExpiredRejectedVerification(50L, cutoff);

            assertThat(lockedVerification.getDocumentUrl()).isEqualTo(validUrl);
            verify(mediaFileRepository, never()).findByRelativePathForUpdate(any());
            verify(doctorVerificationRepository, never()).save(any());
        }

        @Test
        void processExpiredRejectedVerification_untrackedInvalidUrlFormat_doesNothing() {
            DoctorVerification snapshot = new DoctorVerification();
            ReflectionTestUtils.setField(snapshot, "id", 50L);
            ReflectionTestUtils.setField(snapshot, "user", user);

            DoctorVerification lockedVerification = new DoctorVerification();
            ReflectionTestUtils.setField(lockedVerification, "id", 50L);
            ReflectionTestUtils.setField(lockedVerification, "user", user);
            ReflectionTestUtils.setField(lockedVerification, "status", VerificationStatus.REJECTED);
            ReflectionTestUtils.setField(lockedVerification, "documentUrl", "https://external-storage.com/file.png");
            ReflectionTestUtils.setField(lockedVerification, "updatedAt", Instant.now().minus(40, ChronoUnit.DAYS));

            when(doctorVerificationRepository.findById(50L)).thenReturn(Optional.of(snapshot));
            when(userRepository.findAllByIdInOrderByIdAscForUpdate(List.of(1L))).thenReturn(List.of(user));
            when(doctorVerificationRepository.findByIdForUpdate(50L)).thenReturn(Optional.of(lockedVerification));

            Instant cutoff = Instant.now().minus(30, ChronoUnit.DAYS);
            processor.processExpiredRejectedVerification(50L, cutoff);

            verify(mediaFileRepository, never()).findByRelativePathForUpdate(any());
            verify(doctorVerificationRepository, never()).save(any());
        }

        @Test
        void processExpiredRejectedVerification_wrongOwnerInPath_doesNothing() {
            DoctorVerification snapshot = new DoctorVerification();
            ReflectionTestUtils.setField(snapshot, "id", 50L);
            ReflectionTestUtils.setField(snapshot, "user", user); // userId is 1

            DoctorVerification lockedVerification = new DoctorVerification();
            ReflectionTestUtils.setField(lockedVerification, "id", 50L);
            ReflectionTestUtils.setField(lockedVerification, "user", user);
            ReflectionTestUtils.setField(lockedVerification, "status", VerificationStatus.REJECTED);
            // Path belongs to owner 999 instead of 1
            ReflectionTestUtils.setField(lockedVerification, "documentUrl", "/media/files/doctor-verifications/999/2026/08/550e8400-e29b-41d4-a716-446655440000.jpg");
            ReflectionTestUtils.setField(lockedVerification, "updatedAt", Instant.now().minus(40, ChronoUnit.DAYS));

            when(doctorVerificationRepository.findById(50L)).thenReturn(Optional.of(snapshot));
            when(userRepository.findAllByIdInOrderByIdAscForUpdate(List.of(1L))).thenReturn(List.of(user));
            when(doctorVerificationRepository.findByIdForUpdate(50L)).thenReturn(Optional.of(lockedVerification));

            Instant cutoff = Instant.now().minus(30, ChronoUnit.DAYS);
            processor.processExpiredRejectedVerification(50L, cutoff);

            verify(mediaFileRepository, never()).findByRelativePathForUpdate(any());
            verify(doctorVerificationRepository, never()).save(any());
        }

        @Test
        void processExpiredRejectedVerification_wrongOwnerInMediaFile_doesNothing() {
            DoctorVerification snapshot = new DoctorVerification();
            ReflectionTestUtils.setField(snapshot, "id", 50L);
            ReflectionTestUtils.setField(snapshot, "user", user);

            DoctorVerification lockedVerification = new DoctorVerification();
            ReflectionTestUtils.setField(lockedVerification, "id", 50L);
            ReflectionTestUtils.setField(lockedVerification, "user", user);
            ReflectionTestUtils.setField(lockedVerification, "status", VerificationStatus.REJECTED);
            ReflectionTestUtils.setField(lockedVerification, "documentUrl", validUrl);
            ReflectionTestUtils.setField(lockedVerification, "updatedAt", Instant.now().minus(40, ChronoUnit.DAYS));

            User otherUser = new User();
            ReflectionTestUtils.setField(otherUser, "id", 999L);

            MediaFile media = new MediaFile();
            ReflectionTestUtils.setField(media, "id", 200L);
            ReflectionTestUtils.setField(media, "owner", otherUser);
            ReflectionTestUtils.setField(media, "category", "doctor-verifications");
            ReflectionTestUtils.setField(media, "status", MediaFileStatus.COMMITTED);
            ReflectionTestUtils.setField(media, "relativePath", validRelativePath);

            when(doctorVerificationRepository.findById(50L)).thenReturn(Optional.of(snapshot));
            when(userRepository.findAllByIdInOrderByIdAscForUpdate(List.of(1L))).thenReturn(List.of(user));
            when(doctorVerificationRepository.findByIdForUpdate(50L)).thenReturn(Optional.of(lockedVerification));
            when(mediaFileRepository.findByRelativePathForUpdate(validRelativePath)).thenReturn(Optional.of(media));

            Instant cutoff = Instant.now().minus(30, ChronoUnit.DAYS);
            processor.processExpiredRejectedVerification(50L, cutoff);

            assertThat(media.getStatus()).isEqualTo(MediaFileStatus.COMMITTED);
            verify(mediaFileRepository, never()).save(any());
            verify(doctorVerificationRepository, never()).save(any());
        }

        @Test
        void processExpiredRejectedVerification_wrongCategoryInMediaFile_doesNothing() {
            DoctorVerification snapshot = new DoctorVerification();
            ReflectionTestUtils.setField(snapshot, "id", 50L);
            ReflectionTestUtils.setField(snapshot, "user", user);

            DoctorVerification lockedVerification = new DoctorVerification();
            ReflectionTestUtils.setField(lockedVerification, "id", 50L);
            ReflectionTestUtils.setField(lockedVerification, "user", user);
            ReflectionTestUtils.setField(lockedVerification, "status", VerificationStatus.REJECTED);
            ReflectionTestUtils.setField(lockedVerification, "documentUrl", validUrl);
            ReflectionTestUtils.setField(lockedVerification, "updatedAt", Instant.now().minus(40, ChronoUnit.DAYS));

            MediaFile media = new MediaFile();
            ReflectionTestUtils.setField(media, "id", 200L);
            ReflectionTestUtils.setField(media, "owner", user);
            ReflectionTestUtils.setField(media, "category", "avatars");
            ReflectionTestUtils.setField(media, "status", MediaFileStatus.COMMITTED);
            ReflectionTestUtils.setField(media, "relativePath", validRelativePath);

            when(doctorVerificationRepository.findById(50L)).thenReturn(Optional.of(snapshot));
            when(userRepository.findAllByIdInOrderByIdAscForUpdate(List.of(1L))).thenReturn(List.of(user));
            when(doctorVerificationRepository.findByIdForUpdate(50L)).thenReturn(Optional.of(lockedVerification));
            when(mediaFileRepository.findByRelativePathForUpdate(validRelativePath)).thenReturn(Optional.of(media));

            Instant cutoff = Instant.now().minus(30, ChronoUnit.DAYS);
            processor.processExpiredRejectedVerification(50L, cutoff);

            assertThat(media.getStatus()).isEqualTo(MediaFileStatus.COMMITTED);
            verify(mediaFileRepository, never()).save(any());
            verify(doctorVerificationRepository, never()).save(any());
        }
    }

    @Nested
    @DisplayName("Phase 3: PENDING_DELETE Assets")
    class Phase3Tests {

        @Test
        void processPendingDeleteMedia_existingFile_deletesAndSetsPurged() throws IOException {
            MediaFile media = new MediaFile();
            ReflectionTestUtils.setField(media, "id", 300L);
            ReflectionTestUtils.setField(media, "owner", user);
            ReflectionTestUtils.setField(media, "status", MediaFileStatus.PENDING_DELETE);
            ReflectionTestUtils.setField(media, "relativePath", "doctor-verifications/1/2026/08/test.jpg");

            stubPendingDeleteLookup(media);
            when(mediaStorage.deleteIfExists("doctor-verifications/1/2026/08/test.jpg")).thenReturn(true);

            processor.processPendingDeleteMedia(300L);

            assertThat(media.getStatus()).isEqualTo(MediaFileStatus.PURGED);
            assertThat(media.getPurgedAt()).isNotNull();
            verify(mediaFileRepository).save(media);
        }

        @Test
        void processPendingDeleteMedia_missingFile_succeedsAndSetsPurged() throws IOException {
            MediaFile media = new MediaFile();
            ReflectionTestUtils.setField(media, "id", 300L);
            ReflectionTestUtils.setField(media, "owner", user);
            ReflectionTestUtils.setField(media, "status", MediaFileStatus.PENDING_DELETE);
            ReflectionTestUtils.setField(media, "relativePath", "doctor-verifications/1/2026/08/missing.jpg");

            stubPendingDeleteLookup(media);
            when(mediaStorage.deleteIfExists("doctor-verifications/1/2026/08/missing.jpg")).thenReturn(false);

            processor.processPendingDeleteMedia(300L);

            assertThat(media.getStatus()).isEqualTo(MediaFileStatus.PURGED);
            assertThat(media.getPurgedAt()).isNotNull();
            verify(mediaFileRepository).save(media);
        }

        @Test
        void processPendingDeleteMedia_storageThrowsIOException_throwsRuntimeExceptionForRollback() throws IOException {
            MediaFile media = new MediaFile();
            ReflectionTestUtils.setField(media, "id", 300L);
            ReflectionTestUtils.setField(media, "owner", user);
            ReflectionTestUtils.setField(media, "status", MediaFileStatus.PENDING_DELETE);
            ReflectionTestUtils.setField(media, "relativePath", "doctor-verifications/1/2026/08/test.jpg");

            stubPendingDeleteLookup(media);
            when(mediaStorage.deleteIfExists("doctor-verifications/1/2026/08/test.jpg"))
                    .thenThrow(new IOException("Disk I/O error"));

            assertThatThrownBy(() -> processor.processPendingDeleteMedia(300L))
                    .isInstanceOf(RuntimeException.class)
                    .hasMessageContaining("Storage deletion failed for media ID 300");

            assertThat(media.getStatus()).isEqualTo(MediaFileStatus.PENDING_DELETE);
            assertThat(media.getPurgedAt()).isNull();
            verify(mediaFileRepository, never()).save(any());
        }

        @Test
        void processPendingDeleteMedia_pathRejection_throwsRuntimeExceptionForRollback() throws IOException {
            MediaFile media = new MediaFile();
            ReflectionTestUtils.setField(media, "id", 300L);
            ReflectionTestUtils.setField(media, "owner", user);
            ReflectionTestUtils.setField(media, "status", MediaFileStatus.PENDING_DELETE);
            ReflectionTestUtils.setField(media, "relativePath", "doctor-verifications/../bad.jpg");

            stubPendingDeleteLookup(media);
            when(mediaStorage.deleteIfExists("doctor-verifications/../bad.jpg"))
                    .thenThrow(new SecurityException("Path escape"));

            assertThatThrownBy(() -> processor.processPendingDeleteMedia(300L))
                    .isInstanceOf(RuntimeException.class);

            assertThat(media.getStatus()).isEqualTo(MediaFileStatus.PENDING_DELETE);
            assertThat(media.getPurgedAt()).isNull();
            verify(mediaFileRepository, never()).save(any());
        }

        @Test
        void processPendingDeleteMedia_notPendingDelete_doesNothing() throws IOException {
            MediaFile media = new MediaFile();
            ReflectionTestUtils.setField(media, "id", 300L);
            ReflectionTestUtils.setField(media, "owner", user);
            ReflectionTestUtils.setField(media, "status", MediaFileStatus.COMMITTED);
            ReflectionTestUtils.setField(media, "relativePath", "doctor-verifications/1/2026/08/test.jpg");

            stubPendingDeleteLookup(media);

            processor.processPendingDeleteMedia(300L);

            verify(mediaStorage, never()).deleteIfExists(any());
            verify(mediaFileRepository, never()).save(any());
        }

        @Test
        void processPendingDeleteMedia_linkedPendingVerification_doesNotDelete() throws IOException {
            MediaFile media = new MediaFile();
            ReflectionTestUtils.setField(media, "id", 300L);
            ReflectionTestUtils.setField(media, "owner", user);
            ReflectionTestUtils.setField(media, "status", MediaFileStatus.PENDING_DELETE);
            ReflectionTestUtils.setField(media, "relativePath", "doctor-verifications/1/2026/08/test.jpg");

            DoctorVerification verification = DoctorVerification.builder()
                    .user(user)
                    .documentUrl("http://localhost:8080/media/files/doctor-verifications/1/2026/08/test.jpg")
                    .status(VerificationStatus.PENDING)
                    .build();
            ReflectionTestUtils.setField(verification, "id", 50L);

            when(mediaFileRepository.findById(300L)).thenReturn(Optional.of(media));
            when(userRepository.findAllByIdInOrderByIdAscForUpdate(List.of(1L))).thenReturn(List.of(user));
            when(doctorVerificationRepository.findFirstByDocumentUrlEndingWith(
                    "/media/files/doctor-verifications/1/2026/08/test.jpg"))
                    .thenReturn(Optional.of(verification));
            when(doctorVerificationRepository.findByIdForUpdate(50L)).thenReturn(Optional.of(verification));
            when(mediaFileRepository.findByIdForUpdate(300L)).thenReturn(Optional.of(media));

            processor.processPendingDeleteMedia(300L);

            verify(mediaStorage, never()).deleteIfExists(any());
            verify(mediaFileRepository, never()).save(any());
        }

        private void stubPendingDeleteLookup(MediaFile media) {
            String suffix = "/media/files/" + media.getRelativePath();
            when(mediaFileRepository.findById(300L)).thenReturn(Optional.of(media));
            when(userRepository.findAllByIdInOrderByIdAscForUpdate(List.of(1L))).thenReturn(List.of(user));
            when(doctorVerificationRepository.findFirstByDocumentUrlEndingWith(suffix)).thenReturn(Optional.empty());
            when(mediaFileRepository.findByIdForUpdate(300L)).thenReturn(Optional.of(media));
        }
    }
}
