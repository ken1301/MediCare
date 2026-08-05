package com.carenest.backend.features.media.service.impl;

import com.carenest.backend.core.exception.BadRequestException;
import com.carenest.backend.core.exception.ResourceNotFoundException;
import com.carenest.backend.features.auth.entity.User;
import com.carenest.backend.features.auth.enums.Role;
import com.carenest.backend.features.doctorverification.entity.DoctorVerification;
import com.carenest.backend.features.doctorverification.repository.DoctorVerificationRepository;
import com.carenest.backend.features.media.dto.response.MediaUploadResponse;
import com.carenest.backend.features.media.service.MediaService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class MediaServiceImpl implements MediaService {

    private static final java.time.ZoneId BUSINESS_ZONE = java.time.ZoneId.of("Asia/Ho_Chi_Minh");

    private final DoctorVerificationRepository doctorVerificationRepository;

    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
            "image/jpeg",
            "image/png",
            "image/webp"
    );

    @Value("${app.media.upload-dir:uploads/media}")
    private String uploadDir;

    @Value("${app.media.max-image-size-bytes:5242880}")
    private long maxImageSizeBytes;

    @Override
    public MediaUploadResponse uploadImage(MultipartFile file, String category) {
        validateImage(file);

        String safeCategory = sanitizePathSegment(category == null || category.isBlank() ? "general" : category);
        if ("articles".equals(safeCategory) && !canPublishArticleMedia()) {
            throw new AccessDeniedException("Only doctors and admins can upload public article media");
        }
        if (!"articles".equals(safeCategory) && !"doctor-verifications".equals(safeCategory)) {
            throw new BadRequestException("Unsupported media category");
        }
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        String extension = resolveExtension(file);
        String storedName = UUID.randomUUID() + extension;
        Path relativePath;
        if ("doctor-verifications".equals(safeCategory)) {
            User currentUser = currentUser();
            if (currentUser.getRole() != Role.DOCTOR && currentUser.getRole() != Role.ADMIN) {
                throw new AccessDeniedException("Only doctors and admins can upload verification media");
            }
            relativePath = Path.of(
                    safeCategory,
                    String.valueOf(currentUser.getId()),
                    String.valueOf(today.getYear()),
                    String.format("%02d", today.getMonthValue()),
                    storedName
            );
        } else {
            relativePath = Path.of(
                    safeCategory,
                    String.valueOf(today.getYear()),
                    String.format("%02d", today.getMonthValue()),
                    storedName
            );
        }
        Path root = Path.of(uploadDir).toAbsolutePath().normalize();
        Path target = root.resolve(relativePath).normalize();

        if (!target.startsWith(root)) {
            throw new BadRequestException("Đường dẫn tải lên không hợp lệ");
        }

        try {
            Files.createDirectories(target.getParent());
            Files.copy(file.getInputStream(), target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new BadRequestException("Không thể lưu tệp đã tải lên");
        }

        String url = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/media/files/")
                .path(relativePath.toString().replace("\\", "/"))
                .toUriString();

        return MediaUploadResponse.builder()
                .fileName(storedName)
                .contentType(file.getContentType())
                .size(file.getSize())
                .url(url)
                .build();
    }

    @Override
    public Resource loadAuthorizedFile(String relativePath) {
        Path safeRelativePath = validateRelativePath(relativePath);
        String normalizedPath = safeRelativePath.toString().replace('\\', '/');
        String[] segments = normalizedPath.split("/");
        if (segments.length < 4) {
            throw new AccessDeniedException("Invalid media path");
        }
        if ("articles".equals(segments[0])) {
            return loadFile(safeRelativePath, normalizedPath);
        }
        if (!"doctor-verifications".equals(segments[0])) {
            throw new AccessDeniedException("Private media access is not allowed for this category");
        }

        User currentUser = currentUser();
        Long ownerId = resolveOwnerId(normalizedPath, segments);
        boolean isAdmin = currentUser.getRole() == Role.ADMIN;
        if (!isAdmin && !currentUser.getId().equals(ownerId)) {
            throw new AccessDeniedException("You do not have access to this media");
        }

        return loadFile(safeRelativePath, normalizedPath);
    }

    private Long resolveOwnerId(String normalizedPath, String[] segments) {
        // New files include the owner ID immediately after the category.
        if (segments.length >= 5) {
            try {
                return Long.valueOf(segments[1]);
            } catch (NumberFormatException ignored) {
                throw new AccessDeniedException("Invalid private media path");
            }
        }

        // Legacy files are authorized only when a verification row owns the exact URL suffix.
        String suffix = "/media/files/" + normalizedPath;
        DoctorVerification verification = doctorVerificationRepository
                .findFirstByDocumentUrlEndingWith(suffix)
                .orElseThrow(() -> new AccessDeniedException("Unregistered private media"));
        return verification.getUser().getId();
    }

    private Path validateRelativePath(String relativePath) {
        if (relativePath == null || relativePath.isBlank() || relativePath.contains("\\")) {
            throw new AccessDeniedException("Invalid media path");
        }
        Path path = Path.of(relativePath).normalize();
        if (path.isAbsolute() || path.startsWith("..") || relativePath.contains("../")) {
            throw new AccessDeniedException("Invalid media path");
        }
        return path;
    }

    private Resource loadFile(Path safeRelativePath, String normalizedPath) {
        Path root = Path.of(uploadDir).toAbsolutePath().normalize();
        Path target = root.resolve(safeRelativePath).normalize();
        if (!target.startsWith(root) || !Files.isRegularFile(target)) {
            throw new ResourceNotFoundException("Media file not found: " + normalizedPath);
        }
        return new FileSystemResource(target);
    }

    private User currentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof User user)) {
            throw new AccessDeniedException("Authentication required");
        }
        return user;
    }

    private void validateImage(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Vui lòng chọn ảnh cần tải lên");
        }

        String contentType = file.getContentType();
        if (contentType == null || !ALLOWED_CONTENT_TYPES.contains(contentType.toLowerCase(Locale.ROOT))) {
            throw new BadRequestException("Chỉ hỗ trợ ảnh JPEG, PNG hoặc WEBP");
        }

        if (file.getSize() > maxImageSizeBytes) {
            throw new BadRequestException("Ảnh tải lên quá lớn");
        }
    }

    private String resolveExtension(MultipartFile file) {
        String originalName = StringUtils.cleanPath(file.getOriginalFilename() == null ? "" : file.getOriginalFilename());
        int dotIndex = originalName.lastIndexOf('.');
        if (dotIndex >= 0 && dotIndex < originalName.length() - 1) {
            String extension = originalName.substring(dotIndex).toLowerCase(Locale.ROOT);
            if (extension.matches("\\.(jpg|jpeg|png|webp)")) {
                return extension;
            }
        }

        String contentType = file.getContentType();
        if ("image/png".equalsIgnoreCase(contentType)) {
            return ".png";
        }
        if ("image/webp".equalsIgnoreCase(contentType)) {
            return ".webp";
        }
        return ".jpg";
    }

    private String sanitizePathSegment(String value) {
        String sanitized = value.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]", "-");
        return sanitized.isBlank() ? "general" : sanitized;
    }

    private boolean canPublishArticleMedia() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null
                && authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_DOCTOR".equals(authority.getAuthority())
                        || "ROLE_ADMIN".equals(authority.getAuthority()));
    }
}
