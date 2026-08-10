package com.carenest.backend.features.media.service.impl;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import com.carenest.backend.features.doctorverification.repository.DoctorVerificationRepository;
import com.carenest.backend.features.doctorverification.entity.DoctorVerification;
import com.carenest.backend.features.media.dto.response.MediaUploadResponse;
import com.carenest.backend.features.auth.entity.User;
import com.carenest.backend.features.auth.enums.Role;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.TimeZone;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MediaServiceImplTest {

    @TempDir
    Path uploadDir;

    @Mock
    private DoctorVerificationRepository doctorVerificationRepository;

    @InjectMocks
    private MediaServiceImpl mediaService;

    @AfterEach
    void tearDown() {
        RequestContextHolder.resetRequestAttributes();
        org.springframework.security.core.context.SecurityContextHolder.clearContext();
    }

    @Test
    void userCannotUploadPublicArticleMedia() {
        authenticate("ROLE_USER");
        ReflectionTestUtils.setField(mediaService, "maxImageSizeBytes", 5L * 1024 * 1024);

        assertThrows(AccessDeniedException.class, () -> mediaService.uploadImage(
                image(), "articles"));
    }

    @Test
    void doctorCanUploadPublicArticleMedia() {
        authenticate("ROLE_DOCTOR");
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setScheme("http");
        request.setServerName("localhost");
        request.setServerPort(8080);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        ReflectionTestUtils.setField(mediaService, "uploadDir", uploadDir.toString());
        ReflectionTestUtils.setField(mediaService, "maxImageSizeBytes", 5L * 1024 * 1024);

        assertDoesNotThrow(() -> mediaService.uploadImage(image(), "articles"));
    }

    @Test
    void doctorVerificationUploadUsesOwnerScopedPath() throws Exception {
        User doctor = user(42L, Role.DOCTOR);
        authenticate(doctor);
        ReflectionTestUtils.setField(mediaService, "uploadDir", uploadDir.toString());
        ReflectionTestUtils.setField(mediaService, "maxImageSizeBytes", 5L * 1024 * 1024);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setScheme("http");
        request.setServerName("localhost");
        request.setServerPort(8080);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        var response = mediaService.uploadImage(image(), "doctor-verifications");

        assertTrue(response.getUrl().contains("/doctor-verifications/42/"));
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
        java.nio.file.Files.createDirectories(file.getParent());
        java.nio.file.Files.write(file, new byte[]{1});

        authenticate(user(42L, Role.DOCTOR));
        assertDoesNotThrow(() -> mediaService.loadAuthorizedFile("doctor-verifications/42/2026/08/file.png"));

        authenticate(user(99L, Role.DOCTOR));
        assertThrows(AccessDeniedException.class,
                () -> mediaService.loadAuthorizedFile("doctor-verifications/42/2026/08/file.png"));

        authenticate(user(7L, Role.ADMIN));
        assertDoesNotThrow(() -> mediaService.loadAuthorizedFile("doctor-verifications/42/2026/08/file.png"));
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
        java.nio.file.Files.createDirectories(file.getParent());
        java.nio.file.Files.write(file, new byte[]{1});
        authenticate(doctor);

        assertDoesNotThrow(() -> mediaService.loadAuthorizedFile("doctor-verifications/2026/08/file.png"));
    }

    @Test
    void publicArticleFileDoesNotRequireAuthentication() throws Exception {
        ReflectionTestUtils.setField(mediaService, "uploadDir", uploadDir.toString());
        Path file = uploadDir.resolve("articles/2026/08/file.png");
        java.nio.file.Files.createDirectories(file.getParent());
        java.nio.file.Files.write(file, new byte[]{1});
        org.springframework.security.core.context.SecurityContextHolder.clearContext();

        assertDoesNotThrow(() -> mediaService.loadAuthorizedFile("articles/2026/08/file.png"));
    }

    @Test
    void pathTraversalIsRejected() {
        authenticate(user(42L, Role.DOCTOR));
        assertThrows(AccessDeniedException.class,
                () -> mediaService.loadAuthorizedFile("doctor-verifications/42/../../secret.png"));
    }

    private void authenticate(String authority) {
        RequestContextHolder.resetRequestAttributes();
        var authentication = new UsernamePasswordAuthenticationToken(
                "user@example.com", "n/a", List.of(new SimpleGrantedAuthority(authority)));
        org.springframework.security.core.context.SecurityContextHolder.getContext()
                .setAuthentication(authentication);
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
                .build();
        user.setId(id);
        return user;
    }

    private MockMultipartFile image() {
        return new MockMultipartFile("file", "article.png", "image/png", new byte[]{1, 2, 3});
    }
}
