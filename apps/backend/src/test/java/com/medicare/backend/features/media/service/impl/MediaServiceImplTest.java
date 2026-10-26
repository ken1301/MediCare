package com.medicare.backend.features.media.service.impl;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.core.exception.RateLimitExceededException;
import com.medicare.backend.core.ratelimit.RedisAtomicCounter;
import com.medicare.backend.core.exception.ResourceNotFoundException;
import com.medicare.backend.features.doctorverification.repository.DoctorVerificationRepository;
import com.medicare.backend.features.doctorverification.entity.DoctorVerification;
import com.medicare.backend.features.doctorverification.service.DoctorCredentialPolicy;
import com.medicare.backend.features.media.dto.response.MediaUploadResponse;
import com.medicare.backend.features.media.entity.MediaFile;
import com.medicare.backend.features.media.enums.MediaFileStatus;
import com.medicare.backend.features.media.repository.MediaFileRepository;
import com.medicare.backend.features.media.storage.MediaStorage;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.Role;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;
import java.util.TimeZone;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MediaServiceImplTest {

    @TempDir
    Path uploadDir;

    @Mock
    private DoctorVerificationRepository doctorVerificationRepository;

    @Mock
    private DoctorCredentialPolicy doctorCredentialPolicy;

    @Mock
    private MediaFileRepository mediaFileRepository;

    @Mock
    private RedisAtomicCounter redisAtomicCounter;

    @Mock
    private MediaStorage mediaStorage;

    @InjectMocks
    private MediaServiceImpl mediaService;

    @BeforeEach
    void configureCredentialPolicy() {
        lenient().when(doctorCredentialPolicy.isEligibleDoctor(any(User.class))).thenReturn(true);
    }

    @AfterEach
    void tearDown() {
        RequestContextHolder.resetRequestAttributes();
        org.springframework.security.core.context.SecurityContextHolder.clearContext();
    }

    @Test
    void uploadRejectsContentTypeSpoofing() {
        MockMultipartFile spoofedImage = new MockMultipartFile(
                "file", "spoofed.png", "image/png", new byte[]{1, 2, 3}
        );

        assertThrows(BadRequestException.class,
                () -> mediaService.uploadImage(spoofedImage, "articles"));
        verifyNoInteractions(mediaFileRepository);
    }

    @Test
    void userCannotUploadPublicArticleMedia() {
        authenticate(user(41L, Role.USER));
        ReflectionTestUtils.setField(mediaService, "maxImageSizeBytes", 5L * 1024 * 1024);

        assertThrows(AccessDeniedException.class, () -> mediaService.uploadImage(
                image(), "articles"));
    }

    @Test
    void uploadRejectsAuthenticatedSubjectAfterUploadRateLimit() {
        ReflectionTestUtils.setField(mediaService, "maxImageSizeBytes", 5L * 1024 * 1024);
        authenticate(user(42L, Role.DOCTOR));
        when(redisAtomicCounter.increment(anyString(), eq(java.time.Duration.ofMinutes(1))))
                .thenReturn(11L);

        assertThrows(RateLimitExceededException.class,
                () -> mediaService.uploadImage(image(), "articles"));
        verifyNoInteractions(mediaFileRepository);
    }
    @Test
    void doctorCanUploadPublicArticleMedia() {
        authenticate(user(42L, Role.DOCTOR));
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setScheme("http");
        request.setServerName("localhost");
        request.setServerPort(8080);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        ReflectionTestUtils.setField(mediaService, "uploadDir", uploadDir.toString());
        ReflectionTestUtils.setField(mediaService, "maxImageSizeBytes", 5L * 1024 * 1024);

        assertDoesNotThrow(() -> mediaService.uploadImage(image(), "articles"));
        verifyNoInteractions(mediaFileRepository);
    }

    @Test
    void expiredDoctorCannotUploadPublicArticleMedia() {
        User doctor = user(42L, Role.DOCTOR);
        authenticate(doctor);
        when(doctorCredentialPolicy.isEligibleDoctor(doctor)).thenReturn(false);
        ReflectionTestUtils.setField(mediaService, "maxImageSizeBytes", 5L * 1024 * 1024);

        assertThrows(AccessDeniedException.class, () -> mediaService.uploadImage(image(), "articles"));

        verifyNoInteractions(mediaStorage, mediaFileRepository, redisAtomicCounter);
    }

    @Test
    void azureBlobUploadFailureIsReportedAsServerFailure() throws Exception {
        authenticate(user(42L, Role.DOCTOR));
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setScheme("https");
        request.setServerName("medicare.example.test");
        request.setServerPort(443);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        ReflectionTestUtils.setField(mediaService, "storageProvider", "azure-blob");
        ReflectionTestUtils.setField(mediaService, "maxImageSizeBytes", 5L * 1024 * 1024);
        doThrow(new IOException("storage unavailable")).when(mediaStorage).store(
                anyString(),
                any(java.io.InputStream.class),
                org.mockito.ArgumentMatchers.anyLong(),
                anyString()
        );

        assertThrows(IllegalStateException.class, () -> mediaService.uploadImage(image(), "articles"));
        verify(mediaStorage).store(anyString(), any(java.io.InputStream.class),
                org.mockito.ArgumentMatchers.anyLong(), anyString());
        verifyNoInteractions(mediaFileRepository);
    }

    @Test
    void doctorVerificationUploadUsesOwnerScopedPathAndRegistersStagedMediaFile() throws Exception {
        User doctor = user(42L, Role.DOCTOR);
        authenticate(doctor);
        ReflectionTestUtils.setField(mediaService, "uploadDir", uploadDir.toString());
        ReflectionTestUtils.setField(mediaService, "maxImageSizeBytes", 5L * 1024 * 1024);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setScheme("http");
        request.setServerName("localhost");
        request.setServerPort(8080);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        when(mediaFileRepository.saveAndFlush(any(MediaFile.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var response = mediaService.uploadImage(image(), "doctor-verifications");

        assertTrue(response.getUrl().contains("/doctor-verifications/42/"));
        verify(mediaFileRepository).saveAndFlush(argThat(mediaFile ->
                mediaFile.getOwner().getId().equals(42L)
                        && "doctor-verifications".equals(mediaFile.getCategory())
                        && mediaFile.getRelativePath().startsWith("doctor-verifications/42/")
                        && "image/png".equals(mediaFile.getContentType())
                        && mediaFile.getSizeBytes() > 0
                        && mediaFile.getStatus() == MediaFileStatus.STAGED
        ));
    }

    @Test
    void doctorVerificationUpload_persistenceFailureDeletesFileAndRethrows() {
        User doctor = user(42L, Role.DOCTOR);
        authenticate(doctor);
        ReflectionTestUtils.setField(mediaService, "uploadDir", uploadDir.toString());
        ReflectionTestUtils.setField(mediaService, "maxImageSizeBytes", 5L * 1024 * 1024);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setScheme("http");
        request.setServerName("localhost");
        request.setServerPort(8080);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        RuntimeException dbError = new RuntimeException("Database error on flush");
        when(mediaFileRepository.saveAndFlush(any(MediaFile.class))).thenThrow(dbError);

        RuntimeException thrown = assertThrows(RuntimeException.class, () ->
                mediaService.uploadImage(image(), "doctor-verifications"));
        assertEquals("Database error on flush", thrown.getMessage());

        // Verify that no leftover files exist in the upload directory
        try (var stream = Files.walk(uploadDir)) {
            long fileCount = stream.filter(Files::isRegularFile).count();
            assertEquals(0, fileCount);
        } catch (IOException e) {
            fail("Failed to inspect upload directory: " + e.getMessage());
        }
    }

    @Test
    void uploadPathUsesVietnamBusinessDateWhenJvmIsUtc() {
        User doctor = user(42L, Role.DOCTOR);
        authenticate(doctor);
        ReflectionTestUtils.setField(mediaService, "uploadDir", uploadDir.toString());
        ReflectionTestUtils.setField(mediaService, "maxImageSizeBytes", 5L * 1024 * 1024);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setScheme("http");
        request.setServerName("localhost");
        request.setServerPort(8080);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        when(mediaFileRepository.saveAndFlush(any(MediaFile.class))).thenAnswer(invocation -> invocation.getArgument(0));

        LocalDate businessDate = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
        String expectedDirectory = String.format("/doctor-verifications/42/%d/%02d/",
                businessDate.getYear(), businessDate.getMonthValue());
        TimeZone originalTimeZone = TimeZone.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
            MediaUploadResponse response = mediaService.uploadImage(image(), "doctor-verifications");
            assertTrue(response.getUrl().contains(expectedDirectory));
        } finally {
            TimeZone.setDefault(originalTimeZone);
        }
    }

    @Test
    void privateFileIsReadableOnlyByOwnerOrAdmin() throws Exception {
        ReflectionTestUtils.setField(mediaService, "uploadDir", uploadDir.toString());
        Path file = uploadDir.resolve("doctor-verifications/42/2026/08/file.png");
        Files.createDirectories(file.getParent());
        Files.write(file, new byte[]{1});

        authenticate(user(42L, Role.DOCTOR));
        assertDoesNotThrow(() -> mediaService.loadAuthorizedFile("doctor-verifications/42/2026/08/file.png"));

        authenticate(user(99L, Role.DOCTOR));
        assertThrows(AccessDeniedException.class,
                () -> mediaService.loadAuthorizedFile("doctor-verifications/42/2026/08/file.png"));

        authenticate(user(7L, Role.ADMIN));
        assertDoesNotThrow(() -> mediaService.loadAuthorizedFile("doctor-verifications/42/2026/08/file.png"));
    }

    @Test
    void privateSymlinkFileFailsClosedWhereSupported() throws Exception {
        Path outsideFile = Files.createTempFile("outside-media", ".png");
        Path link = uploadDir.resolve("doctor-verifications/42/2026/08/link.png");
        try {
            Files.createDirectories(link.getParent());
            boolean symlinkCreated = false;
            try {
                Files.createSymbolicLink(link, outsideFile);
                symlinkCreated = true;
            } catch (UnsupportedOperationException | IOException | SecurityException ignored) {
                // OS / permission may not support symlinks without elevated privileges
            }
            org.junit.jupiter.api.Assumptions.assumeTrue(symlinkCreated,
                    "Symlink creation not supported in current environment");

            ReflectionTestUtils.setField(mediaService, "uploadDir", uploadDir.toString());
            authenticate(user(42L, Role.DOCTOR));
            assertThrows(AccessDeniedException.class,
                    () -> mediaService.loadAuthorizedFile("doctor-verifications/42/2026/08/link.png"));
        } finally {
            Files.deleteIfExists(link);
            Files.deleteIfExists(outsideFile);
        }
    }

    @Test
    void unregisteredLegacyPrivateFileFailsClosed() {
        authenticate(user(42L, Role.DOCTOR));
        assertThrows(AccessDeniedException.class,
                () -> mediaService.loadAuthorizedFile("doctor-verifications/2026/08/file.png"));
    }

    @Test
    void legacyPrivateFileIsReadableByVerificationOwner() throws Exception {
        User doctor = user(42L, Role.DOCTOR);
        DoctorVerification verification = new DoctorVerification();
        verification.setUser(doctor);
        when(doctorVerificationRepository.findFirstByDocumentUrlEndingWith(
                "/media/files/doctor-verifications/2026/08/file.png"))
                .thenReturn(Optional.of(verification));
        ReflectionTestUtils.setField(mediaService, "uploadDir", uploadDir.toString());
        Path file = uploadDir.resolve("doctor-verifications/2026/08/file.png");
        Files.createDirectories(file.getParent());
        Files.write(file, new byte[]{1});
        authenticate(doctor);

        assertDoesNotThrow(() -> mediaService.loadAuthorizedFile("doctor-verifications/2026/08/file.png"));
    }

    @Test
    void publicArticleFileDoesNotRequireAuthentication() throws Exception {
        ReflectionTestUtils.setField(mediaService, "uploadDir", uploadDir.toString());
        Path file = uploadDir.resolve("articles/2026/08/file.png");
        Files.createDirectories(file.getParent());
        Files.write(file, new byte[]{1});
        org.springframework.security.core.context.SecurityContextHolder.clearContext();

        assertDoesNotThrow(() -> mediaService.loadAuthorizedFile("articles/2026/08/file.png"));
    }

    @Test
    void pathTraversalIsRejected() {
        authenticate(user(42L, Role.DOCTOR));
        assertThrows(AccessDeniedException.class,
                () -> mediaService.loadAuthorizedFile("doctor-verifications/42/../../secret.png"));
    }

    @Test
    void userCanUploadDoctorVerificationMedia_usingOwnerScopedPath() {
        User applicant = user(101L, Role.USER);
        authenticate(applicant);
        ReflectionTestUtils.setField(mediaService, "uploadDir", uploadDir.toString());
        ReflectionTestUtils.setField(mediaService, "maxImageSizeBytes", 5L * 1024 * 1024);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setScheme("http");
        request.setServerName("localhost");
        request.setServerPort(8080);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        when(mediaFileRepository.saveAndFlush(any(MediaFile.class))).thenAnswer(invocation -> invocation.getArgument(0));

        MediaUploadResponse response = mediaService.uploadImage(image(), "doctor-verifications");

        assertTrue(response.getUrl().contains("/doctor-verifications/101/"));
    }

    @Test
    void bindVerificationDocumentUrl_stagedToCommitted() throws Exception {
        ReflectionTestUtils.setField(mediaService, "uploadDir", uploadDir.toString());
        String relativePath = "doctor-verifications/42/2026/08/550e8400-e29b-41d4-a716-446655440000.png";
        Path file = uploadDir.resolve(relativePath);
        Files.createDirectories(file.getParent());
        Files.write(file, new byte[]{1, 2, 3});

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setScheme("http");
        request.setServerName("localhost");
        request.setServerPort(8080);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        MediaFile stagedFile = MediaFile.builder()
                .owner(user(42L, Role.USER))
                .category("doctor-verifications")
                .relativePath(relativePath)
                .contentType("image/png")
                .sizeBytes(3L)
                .status(MediaFileStatus.STAGED)
                .build();

        when(mediaFileRepository.findByRelativePathForUpdate(relativePath)).thenReturn(Optional.of(stagedFile));

        String inputUrl = "https://external.host/media/files/" + relativePath;
        String canonical = mediaService.bindVerificationDocumentUrl(inputUrl, 42L, null);

        assertEquals("http://localhost:8080/media/files/" + relativePath, canonical);
        assertEquals(MediaFileStatus.COMMITTED, stagedFile.getStatus());
        verify(mediaFileRepository).save(stagedFile);
    }

    @Test
    void bindVerificationDocumentUrl_sameUrlIsIdempotent() throws Exception {
        ReflectionTestUtils.setField(mediaService, "uploadDir", uploadDir.toString());
        String relativePath = "doctor-verifications/42/2026/08/550e8400-e29b-41d4-a716-446655440000.png";
        Path file = uploadDir.resolve(relativePath);
        Files.createDirectories(file.getParent());
        Files.write(file, new byte[]{1, 2, 3});

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setScheme("http");
        request.setServerName("localhost");
        request.setServerPort(8080);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        MediaFile committedFile = MediaFile.builder()
                .owner(user(42L, Role.USER))
                .category("doctor-verifications")
                .relativePath(relativePath)
                .contentType("image/png")
                .sizeBytes(3L)
                .status(MediaFileStatus.COMMITTED)
                .build();

        when(mediaFileRepository.findByRelativePathForUpdate(relativePath)).thenReturn(Optional.of(committedFile));

        String url = "http://localhost:8080/media/files/" + relativePath;
        String canonical = mediaService.bindVerificationDocumentUrl(url, 42L, url);

        assertEquals(url, canonical);
        assertEquals(MediaFileStatus.COMMITTED, committedFile.getStatus());
        assertNull(committedFile.getPurgeReason());
        assertNull(committedFile.getPurgeRequestedAt());
    }

    @Test
    void bindVerificationDocumentUrl_replacementMarksOldAssetPendingDelete() throws Exception {
        ReflectionTestUtils.setField(mediaService, "uploadDir", uploadDir.toString());
        String newRelativePath = "doctor-verifications/42/2026/08/550e8400-e29b-41d4-a716-446655440000.png";
        Path newFile = uploadDir.resolve(newRelativePath);
        Files.createDirectories(newFile.getParent());
        Files.write(newFile, new byte[]{1, 2, 3});

        String oldRelativePath = "doctor-verifications/42/2026/08/11111111-2222-3333-4444-555555555555.png";

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setScheme("http");
        request.setServerName("localhost");
        request.setServerPort(8080);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        MediaFile newAsset = MediaFile.builder()
                .owner(user(42L, Role.USER))
                .category("doctor-verifications")
                .relativePath(newRelativePath)
                .contentType("image/png")
                .sizeBytes(3L)
                .status(MediaFileStatus.STAGED)
                .build();

        MediaFile oldAsset = MediaFile.builder()
                .owner(user(42L, Role.USER))
                .category("doctor-verifications")
                .relativePath(oldRelativePath)
                .contentType("image/png")
                .sizeBytes(10L)
                .status(MediaFileStatus.COMMITTED)
                .build();

        when(mediaFileRepository.findByRelativePathForUpdate(newRelativePath)).thenReturn(Optional.of(newAsset));
        when(mediaFileRepository.findByRelativePathForUpdate(oldRelativePath)).thenReturn(Optional.of(oldAsset));

        String newUrl = "http://localhost:8080/media/files/" + newRelativePath;
        String oldUrl = "http://localhost:8080/media/files/" + oldRelativePath;

        String canonical = mediaService.bindVerificationDocumentUrl(newUrl, 42L, oldUrl);

        assertEquals(newUrl, canonical);
        assertEquals(MediaFileStatus.COMMITTED, newAsset.getStatus());
        assertEquals(MediaFileStatus.PENDING_DELETE, oldAsset.getStatus());
        assertEquals("Replaced doctor verification document", oldAsset.getPurgeReason());
        assertNotNull(oldAsset.getPurgeRequestedAt());
        verify(mediaFileRepository).save(newAsset);
        verify(mediaFileRepository).save(oldAsset);
    }

    @Test
    void bindVerificationDocumentUrl_replacementDoesNotModifyOtherUserAsset() throws Exception {
        ReflectionTestUtils.setField(mediaService, "uploadDir", uploadDir.toString());
        String newRelativePath = "doctor-verifications/42/2026/08/550e8400-e29b-41d4-a716-446655440000.png";
        Path newFile = uploadDir.resolve(newRelativePath);
        Files.createDirectories(newFile.getParent());
        Files.write(newFile, new byte[]{1, 2, 3});

        String oldRelativePath = "doctor-verifications/99/2026/08/11111111-2222-3333-4444-555555555555.png";

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setScheme("http");
        request.setServerName("localhost");
        request.setServerPort(8080);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        MediaFile newAsset = MediaFile.builder()
                .owner(user(42L, Role.USER))
                .category("doctor-verifications")
                .relativePath(newRelativePath)
                .contentType("image/png")
                .sizeBytes(3L)
                .status(MediaFileStatus.STAGED)
                .build();

        MediaFile otherUserOldAsset = MediaFile.builder()
                .owner(user(99L, Role.USER))
                .category("doctor-verifications")
                .relativePath(oldRelativePath)
                .contentType("image/png")
                .sizeBytes(10L)
                .status(MediaFileStatus.COMMITTED)
                .build();

        when(mediaFileRepository.findByRelativePathForUpdate(newRelativePath)).thenReturn(Optional.of(newAsset));
        when(mediaFileRepository.findByRelativePathForUpdate(oldRelativePath)).thenReturn(Optional.of(otherUserOldAsset));

        String newUrl = "http://localhost:8080/media/files/" + newRelativePath;
        String oldUrl = "http://localhost:8080/media/files/" + oldRelativePath;

        mediaService.bindVerificationDocumentUrl(newUrl, 42L, oldUrl);

        // Other user asset remains COMMITTED and unmodified
        assertEquals(MediaFileStatus.COMMITTED, otherUserOldAsset.getStatus());
        assertNull(otherUserOldAsset.getPurgeReason());
        assertNull(otherUserOldAsset.getPurgeRequestedAt());
        verify(mediaFileRepository, never()).save(otherUserOldAsset);
    }

    @Test
    void bindVerificationDocumentUrl_untrackedOrPurgedOrWrongOwnerRejects() throws Exception {
        ReflectionTestUtils.setField(mediaService, "uploadDir", uploadDir.toString());
        String relativePath = "doctor-verifications/42/2026/08/550e8400-e29b-41d4-a716-446655440000.png";
        Path file = uploadDir.resolve(relativePath);
        Files.createDirectories(file.getParent());
        Files.write(file, new byte[]{1, 2, 3});

        String url = "http://localhost:8080/media/files/" + relativePath;

        // 1. Untracked file (no media_files row)
        when(mediaFileRepository.findByRelativePathForUpdate(relativePath)).thenReturn(Optional.empty());
        assertThrows(BadRequestException.class, () -> mediaService.bindVerificationDocumentUrl(url, 42L, null));

        // 2. PURGED status
        MediaFile purgedFile = MediaFile.builder()
                .owner(user(42L, Role.USER))
                .category("doctor-verifications")
                .relativePath(relativePath)
                .contentType("image/png")
                .sizeBytes(3L)
                .status(MediaFileStatus.PURGED)
                .build();
        when(mediaFileRepository.findByRelativePathForUpdate(relativePath)).thenReturn(Optional.of(purgedFile));
        assertThrows(BadRequestException.class, () -> mediaService.bindVerificationDocumentUrl(url, 42L, null));

        // 3. Wrong owner in DB record
        MediaFile wrongOwnerFile = MediaFile.builder()
                .owner(user(99L, Role.USER))
                .category("doctor-verifications")
                .relativePath(relativePath)
                .contentType("image/png")
                .sizeBytes(3L)
                .status(MediaFileStatus.STAGED)
                .build();
        when(mediaFileRepository.findByRelativePathForUpdate(relativePath)).thenReturn(Optional.of(wrongOwnerFile));
        assertThrows(BadRequestException.class, () -> mediaService.bindVerificationDocumentUrl(url, 42L, null));
    }

    @Test
    void bindVerificationDocumentUrl_crossOwnerUrlRejected() throws Exception {
        ReflectionTestUtils.setField(mediaService, "uploadDir", uploadDir.toString());
        Path file = uploadDir.resolve("doctor-verifications/99/2026/08/550e8400-e29b-41d4-a716-446655440000.png");
        Files.createDirectories(file.getParent());
        Files.write(file, new byte[]{1, 2, 3});

        String url = "http://localhost:8080/media/files/doctor-verifications/99/2026/08/550e8400-e29b-41d4-a716-446655440000.png";
        assertThrows(BadRequestException.class, () -> mediaService.bindVerificationDocumentUrl(url, 42L, null));
    }

    @Test
    void bindVerificationDocumentUrl_malformedUrlRejected() {
        ReflectionTestUtils.setField(mediaService, "uploadDir", uploadDir.toString());

        // Category not doctor-verifications
        assertThrows(BadRequestException.class, () -> mediaService.bindVerificationDocumentUrl(
                "http://localhost:8080/media/files/articles/42/2026/08/550e8400-e29b-41d4-a716-446655440000.png", 42L, null));

        // Invalid month (13)
        assertThrows(BadRequestException.class, () -> mediaService.bindVerificationDocumentUrl(
                "http://localhost:8080/media/files/doctor-verifications/42/2026/13/550e8400-e29b-41d4-a716-446655440000.png", 42L, null));

        // Invalid month (00)
        assertThrows(BadRequestException.class, () -> mediaService.bindVerificationDocumentUrl(
                "http://localhost:8080/media/files/doctor-verifications/42/2026/00/550e8400-e29b-41d4-a716-446655440000.png", 42L, null));

        // Non-UUID / invalid extension
        assertThrows(BadRequestException.class, () -> mediaService.bindVerificationDocumentUrl(
                "http://localhost:8080/media/files/doctor-verifications/42/2026/08/not-a-uuid.pdf", 42L, null));

        // Legacy layout without ownerId
        assertThrows(BadRequestException.class, () -> mediaService.bindVerificationDocumentUrl(
                "http://localhost:8080/media/files/doctor-verifications/2026/08/550e8400-e29b-41d4-a716-446655440000.png", 42L, null));

        // Query parameter present
        assertThrows(BadRequestException.class, () -> mediaService.bindVerificationDocumentUrl(
                "http://localhost:8080/media/files/doctor-verifications/42/2026/08/550e8400-e29b-41d4-a716-446655440000.png?token=secret", 42L, null));

        // Fragment present
        assertThrows(BadRequestException.class, () -> mediaService.bindVerificationDocumentUrl(
                "http://localhost:8080/media/files/doctor-verifications/42/2026/08/550e8400-e29b-41d4-a716-446655440000.png#hash", 42L, null));

        // User info present
        assertThrows(BadRequestException.class, () -> mediaService.bindVerificationDocumentUrl(
                "http://user:pass@localhost:8080/media/files/doctor-verifications/42/2026/08/550e8400-e29b-41d4-a716-446655440000.png", 42L, null));
    }

    @Test
    void bindVerificationDocumentUrl_traversalOrBackslashRejected() {
        ReflectionTestUtils.setField(mediaService, "uploadDir", uploadDir.toString());

        assertThrows(BadRequestException.class, () -> mediaService.bindVerificationDocumentUrl(
                "http://localhost:8080/media/files/doctor-verifications/42/../../secret.png", 42L, null));

        assertThrows(BadRequestException.class, () -> mediaService.bindVerificationDocumentUrl(
                "http://localhost:8080/media/files/doctor-verifications\\42\\2026\\08\\550e8400-e29b-41d4-a716-446655440000.png", 42L, null));

        assertThrows(BadRequestException.class, () -> mediaService.bindVerificationDocumentUrl(
                "http://localhost:8080/media/files/doctor-verifications/42/%2e%2e/secret.png", 42L, null));

        assertThrows(BadRequestException.class, () -> mediaService.bindVerificationDocumentUrl(
                "http://localhost:8080/media/files/doctor-verifications%5c42%5c2026%5c08%5c550e8400-e29b-41d4-a716-446655440000.png", 42L, null));
    }

    @Test
    void bindVerificationDocumentUrl_missingFileThrowsNotFound() {
        ReflectionTestUtils.setField(mediaService, "uploadDir", uploadDir.toString());
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setScheme("http");
        request.setServerName("localhost");
        request.setServerPort(8080);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        String url = "http://localhost:8080/media/files/doctor-verifications/42/2026/08/550e8400-e29b-41d4-a716-446655440000.png";
        assertThrows(ResourceNotFoundException.class, () -> mediaService.bindVerificationDocumentUrl(url, 42L, null));
    }

    private void authenticate(User user) {
        RequestContextHolder.resetRequestAttributes();
        var authentication = new UsernamePasswordAuthenticationToken(
                user, "n/a", user.getAuthorities());
        org.springframework.security.core.context.SecurityContextHolder.getContext()
                .setAuthentication(authentication);
    }

    private User user(Long id, Role role) {
        User user = User.builder()
                .email(id + "@example.com")
                .fullName("Test User")
                .role(role)
                .isActive(true)
                .build();
        user.setId(id);
        return user;
    }

    private MockMultipartFile image() {
        return new MockMultipartFile(
                "file",
                "article.png",
                "image/png",
                new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A}
        );
    }
    @Test
    void uploadFailsClosedWhenCategoryDirectoryIsSymlinkedWhereSupported() throws Exception {
        authenticate(user(42L, Role.DOCTOR));
        ReflectionTestUtils.setField(mediaService, "uploadDir", uploadDir.toString());
        ReflectionTestUtils.setField(mediaService, "maxImageSizeBytes", 5L * 1024 * 1024);
        Path outsideDir = Files.createTempDirectory("outside-media");
        Path categoryLink = uploadDir.resolve("articles");
        try {
            boolean symlinkCreated = false;
            try {
                Files.createSymbolicLink(categoryLink, outsideDir);
                symlinkCreated = true;
            } catch (UnsupportedOperationException | IOException | SecurityException ignored) {
                // OS / permission may not support symlinks without elevated privileges
            }
            org.junit.jupiter.api.Assumptions.assumeTrue(symlinkCreated,
                    "Symlink creation not supported in current environment");

            assertThrows(SecurityException.class,
                    () -> mediaService.uploadImage(image(), "articles"));
        } finally {
            Files.deleteIfExists(categoryLink);
            Files.deleteIfExists(outsideDir);
        }
    }
}
