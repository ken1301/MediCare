package com.medicare.backend.features.media.service.impl;

import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.core.exception.ResourceNotFoundException;
import com.medicare.backend.core.exception.RateLimitExceededException;
import com.medicare.backend.core.ratelimit.RedisAtomicCounter;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.doctorverification.entity.DoctorVerification;
import com.medicare.backend.features.doctorverification.repository.DoctorVerificationRepository;
import com.medicare.backend.features.doctorverification.service.DoctorCredentialPolicy;
import com.medicare.backend.features.media.dto.response.MediaUploadResponse;
import com.medicare.backend.features.media.entity.MediaFile;
import com.medicare.backend.features.media.enums.MediaFileStatus;
import com.medicare.backend.features.media.repository.MediaFileRepository;
import com.medicare.backend.features.media.service.MediaService;
import com.medicare.backend.features.media.storage.MediaStorage;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class MediaServiceImpl implements MediaService {

    private static final java.time.ZoneId BUSINESS_ZONE = java.time.ZoneId.of("Asia/Ho_Chi_Minh");

    private final DoctorVerificationRepository doctorVerificationRepository;
    private final DoctorCredentialPolicy doctorCredentialPolicy;
    private final MediaFileRepository mediaFileRepository;
    private final RedisAtomicCounter redisAtomicCounter;
    private final MediaStorage mediaStorage;

    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
            "image/jpeg",
            "image/png",
            "image/webp"
    );

    @Value("${app.media.upload-dir:uploads/media}")
    private String uploadDir;

    @Value("${app.media.storage-provider:filesystem}")
    private String storageProvider = "filesystem";

    @Value("${app.media.max-image-size-bytes:5242880}")
    private long maxImageSizeBytes;

    @Value("${app.media.uploads-per-minute:10}")
    private int uploadsPerMinute = 10;

    private static final java.util.regex.Pattern VERIFICATION_DOC_PATTERN = java.util.regex.Pattern.compile(
            "^doctor-verifications/(\\d+)/(\\d{4})/(0[1-9]|1[0-2])/([0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12})\\.(jpg|jpeg|png|webp)$"
    );

    @Override
    @Transactional
    public MediaUploadResponse uploadImage(MultipartFile file, String category) {
        validateImage(file);

        String safeCategory = sanitizePathSegment(category == null || category.isBlank() ? "general" : category);
        if ("articles".equals(safeCategory) && !canPublishArticleMedia()) {
            throw new AccessDeniedException("Only doctors and admins can upload public article media");
        }
        if (!"articles".equals(safeCategory) && !"doctor-verifications".equals(safeCategory)) {
            throw new BadRequestException("Unsupported media category");
        }
        enforceUploadRateLimit();
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        String extension = resolveExtension(file);
        String storedName = UUID.randomUUID() + extension;
        Path relativePath;
        if ("doctor-verifications".equals(safeCategory)) {
            User currentUser = currentUser();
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
        String normalizedRelativePath = relativePath.toString().replace('\\', '/');
        Path target = null;
        try {
            if (isAzureBlobStorage()) {
                mediaStorage.store(normalizedRelativePath, file.getInputStream(), file.getSize(), file.getContentType());
            } else {
                Path root = Path.of(uploadDir).toAbsolutePath().normalize();
                target = resolveSafeTarget(root, relativePath);
                Files.createDirectories(target.getParent());
                Files.copy(file.getInputStream(), target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            if (isAzureBlobStorage()) {
                throw new IllegalStateException("Could not store uploaded media", e);
            }
            throw new BadRequestException("Không thể lưu tệp đã tải lên");
        }

        if ("doctor-verifications".equals(safeCategory)) {
            User currentUser = currentUser();
            MediaFile mediaFile = MediaFile.builder()
                    .owner(currentUser)
                    .category(safeCategory)
                    .relativePath(normalizedRelativePath)
                    .contentType(file.getContentType())
                    .sizeBytes(file.getSize())
                    .status(MediaFileStatus.STAGED)
                    .build();
            try {
                mediaFileRepository.saveAndFlush(mediaFile);
            } catch (Exception ex) {
                try {
                    if (isAzureBlobStorage()) {
                        mediaStorage.deleteIfExists(normalizedRelativePath);
                    } else if (target != null) {
                        Files.deleteIfExists(target);
                    }
                } catch (Exception ignored) {
                }
                throw ex;
            }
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
        if (isAzureBlobStorage()) {
            try {
                return mediaStorage.loadResource(normalizedPath);
            } catch (java.nio.file.NoSuchFileException ex) {
                throw new ResourceNotFoundException("Media file not found: " + normalizedPath);
            } catch (IOException ex) {
                throw new IllegalStateException("Could not load media from Azure Blob Storage", ex);
            }
        }

        Path root = Path.of(uploadDir).toAbsolutePath().normalize();
        final Path realRoot;
        try {
            realRoot = root.toRealPath();
        } catch (IOException ex) {
            throw new ResourceNotFoundException("Media file not found: " + normalizedPath);
        }

        Path target = realRoot.resolve(safeRelativePath).normalize();
        if (!target.startsWith(realRoot)) {
            throw new AccessDeniedException("Invalid media path");
        }

        Path current = realRoot;
        for (Path segment : realRoot.relativize(target)) {
            current = current.resolve(segment);
            if (Files.isSymbolicLink(current)) {
                throw new AccessDeniedException("Invalid media path");
            }
        }

        if (!Files.isRegularFile(target, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
            throw new ResourceNotFoundException("Media file not found: " + normalizedPath);
        }
        try {
            Path realTarget = target.toRealPath(java.nio.file.LinkOption.NOFOLLOW_LINKS);
            if (!realTarget.startsWith(realRoot)) {
                throw new AccessDeniedException("Invalid media path");
            }
        } catch (IOException ex) {
            throw new ResourceNotFoundException("Media file not found: " + normalizedPath);
        }
        return new FileSystemResource(target);
    }

    private User currentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof User user)) {
            throw new AccessDeniedException("Authentication required");
        }
        return user;
    }

    private void enforceUploadRateLimit() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new AccessDeniedException("Authentication required");
        }

        Object principal = authentication.getPrincipal();
        String authenticationName = authentication.getName();
        if (authenticationName == null || authenticationName.isBlank()) {
            throw new AccessDeniedException("Authentication required");
        }
        String subject = principal instanceof User user && user.getId() != null
                ? "user:" + user.getId()
                : "name:" + authenticationName;

        long count = redisAtomicCounter.increment(
                "media:upload:" + hash(subject),
                Duration.ofMinutes(1)
        );
        if (count > uploadsPerMinute) {
            throw new RateLimitExceededException(
                    "Bạn đã tải lên quá nhiều tệp trong thời gian ngắn. Vui lòng thử lại sau."
            );
        }
    }

    private String hash(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }
    private void validateImage(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Vui lòng chọn ảnh cần tải lên");
        }

        String contentType = file.getContentType();
        if (contentType == null || !ALLOWED_CONTENT_TYPES.contains(contentType.toLowerCase(Locale.ROOT))) {
            throw new BadRequestException("Chỉ hỗ trợ ảnh JPEG, PNG hoặc WEBP");
        }

        String normalizedContentType = contentType.toLowerCase(Locale.ROOT);
        if (!hasMatchingImageSignature(file, normalizedContentType)) {
            throw new BadRequestException("Nội dung tệp tin không đúng định dạng ảnh cho phép");
        }

        if (file.getSize() > maxImageSizeBytes) {
            throw new BadRequestException("Ảnh tải lên quá lớn");
        }
    }

    private boolean hasMatchingImageSignature(MultipartFile file, String contentType) {
        try (java.io.InputStream inputStream = file.getInputStream()) {
            byte[] header = inputStream.readNBytes(12);
            if ("image/jpeg".equals(contentType)) {
                return header.length >= 3
                        && (header[0] & 0xFF) == 0xFF
                        && (header[1] & 0xFF) == 0xD8
                        && (header[2] & 0xFF) == 0xFF;
            }
            if ("image/png".equals(contentType)) {
                byte[] signature = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
                return header.length >= signature.length
                        && java.util.Arrays.equals(java.util.Arrays.copyOf(header, signature.length), signature);
            }
            if ("image/webp".equals(contentType)) {
                return header.length >= 12
                        && header[0] == 'R' && header[1] == 'I' && header[2] == 'F' && header[3] == 'F'
                        && header[8] == 'W' && header[9] == 'E' && header[10] == 'B' && header[11] == 'P';
            }
            return false;
        } catch (IOException ex) {
            return false;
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

    @Override
    @Transactional
    public String bindVerificationDocumentUrl(String documentUrl, Long ownerId, String priorDocumentUrl) {
        if (documentUrl == null || documentUrl.isBlank() || ownerId == null) {
            throw new BadRequestException("Tài liệu xác thực không hợp lệ");
        }

        String trimmedUrl = documentUrl.trim();
        String lowerUrl = trimmedUrl.toLowerCase(Locale.ROOT);
        if (trimmedUrl.contains("\\") || trimmedUrl.contains("..")
                || lowerUrl.contains("%5c") || lowerUrl.contains("%2e") || lowerUrl.contains("%2f")) {
            throw new BadRequestException("Đường dẫn tài liệu không hợp lệ");
        }

        java.net.URI uri;
        try {
            uri = java.net.URI.create(trimmedUrl);
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("URL tài liệu không hợp lệ");
        }

        String scheme = uri.getScheme();
        if (scheme == null || (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme))) {
            throw new BadRequestException("Giao thức URL tài liệu không hợp lệ");
        }

        if (uri.getHost() == null || uri.getHost().isBlank()) {
            throw new BadRequestException("Host URL tài liệu không hợp lệ");
        }

        if (uri.getRawQuery() != null || uri.getRawFragment() != null || uri.getRawUserInfo() != null) {
            throw new BadRequestException("URL tài liệu không được chứa query, fragment hoặc user info");
        }

        String path = uri.getPath();
        if (path == null) {
            throw new BadRequestException("Đường dẫn URL tài liệu không hợp lệ");
        }

        String marker = "/media/files/";
        int firstIndex = path.indexOf(marker);
        int lastIndex = path.lastIndexOf(marker);
        if (firstIndex == -1 || firstIndex != lastIndex) {
            throw new BadRequestException("Cấu trúc URL tài liệu không hợp lệ");
        }

        String relativePath = path.substring(firstIndex + marker.length());
        var matcher = VERIFICATION_DOC_PATTERN.matcher(relativePath);
        if (!matcher.matches()) {
            throw new BadRequestException("Cấu trúc đường dẫn tài liệu xác thực không hợp lệ");
        }

        Long pathOwnerId;
        try {
            pathOwnerId = Long.valueOf(matcher.group(1));
        } catch (NumberFormatException e) {
            throw new BadRequestException("ID người sở hữu trong URL tài liệu không hợp lệ");
        }

        if (!ownerId.equals(pathOwnerId)) {
            throw new BadRequestException("Tài liệu xác thực không thuộc về người dùng hiện tại");
        }

        Path safeRelativePath = validateRelativePath(relativePath);
        loadFile(safeRelativePath, relativePath);

        MediaFile newAsset = mediaFileRepository.findByRelativePathForUpdate(relativePath)
                .orElseThrow(() -> new BadRequestException("Tài liệu xác thực không tồn tại trong hệ thống"));

        if (newAsset.getOwner() == null || !ownerId.equals(newAsset.getOwner().getId())) {
            throw new BadRequestException("Tài liệu xác thực không thuộc về người dùng hiện tại");
        }

        if (!"doctor-verifications".equals(newAsset.getCategory())) {
            throw new BadRequestException("Danh mục tài liệu không hợp lệ");
        }

        if (newAsset.getStatus() != MediaFileStatus.STAGED && newAsset.getStatus() != MediaFileStatus.COMMITTED) {
            throw new BadRequestException("Trạng thái tài liệu xác thực không hợp lệ");
        }

        newAsset.setStatus(MediaFileStatus.COMMITTED);
        mediaFileRepository.save(newAsset);

        if (priorDocumentUrl != null && !priorDocumentUrl.isBlank()) {
            String priorRelativePath = extractRelativePathSafely(priorDocumentUrl);
            if (priorRelativePath != null && !priorRelativePath.equals(relativePath)) {
                mediaFileRepository.findByRelativePathForUpdate(priorRelativePath).ifPresent(oldAsset -> {
                    if (oldAsset.getOwner() != null
                            && ownerId.equals(oldAsset.getOwner().getId())
                            && "doctor-verifications".equals(oldAsset.getCategory())
                            && oldAsset.getStatus() == MediaFileStatus.COMMITTED) {
                        oldAsset.setStatus(MediaFileStatus.PENDING_DELETE);
                        oldAsset.setPurgeReason("Replaced doctor verification document");
                        oldAsset.setPurgeRequestedAt(Instant.now());
                        mediaFileRepository.save(oldAsset);
                    }
                });
            }
        }

        return ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/media/files/")
                .path(relativePath)
                .toUriString();
    }

    private String extractRelativePathSafely(String urlOrPath) {
        if (urlOrPath == null || urlOrPath.isBlank()) {
            return null;
        }
        String marker = "/media/files/";
        int index = urlOrPath.indexOf(marker);
        if (index != -1) {
            return urlOrPath.substring(index + marker.length()).replace('\\', '/').trim();
        }
        return urlOrPath.replace('\\', '/').trim();
    }

    private boolean canPublishArticleMedia() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof User user)) {
            return false;
        }
        if (user.getRole() == Role.ADMIN) {
            return authentication.getAuthorities().stream()
                    .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
        }
        return user.getRole() == Role.DOCTOR
                && authentication.getAuthorities().stream()
                        .anyMatch(authority -> "ROLE_DOCTOR".equals(authority.getAuthority()))
                && doctorCredentialPolicy.isEligibleDoctor(user);
    }

    private boolean isAzureBlobStorage() {
        return "azure-blob".equalsIgnoreCase(storageProvider);
    }

    private Path resolveSafeTarget(Path root, Path relativePath) throws IOException {
        if (!Files.exists(root, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
            Files.createDirectories(root);
        }
        Path realRoot = root.toRealPath();
        Path target = realRoot.resolve(relativePath).normalize();
        if (!target.startsWith(realRoot)) {
            throw new SecurityException("Target path escapes upload root");
        }
        Path current = realRoot;
        for (Path segment : realRoot.relativize(target)) {
            current = current.resolve(segment);
            if (Files.isSymbolicLink(current)) {
                throw new SecurityException("Symbolic link detected in upload path");
            }
        }
        return target;
    }
}
