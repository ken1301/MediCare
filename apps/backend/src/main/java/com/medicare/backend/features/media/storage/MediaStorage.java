package com.medicare.backend.features.media.storage;

import com.azure.storage.blob.BlobClient;
import com.azure.storage.blob.BlobContainerClient;
import com.azure.storage.blob.models.BlobHttpHeaders;
import com.azure.storage.blob.models.BlobStorageException;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.AbstractResource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;

@Component
public class MediaStorage {

    private static final String ALLOWED_CATEGORY_PREFIX = "doctor-verifications/";
    private static final String ARTICLES_CATEGORY_PREFIX = "articles/";

    private final Path rootDir;
    private final boolean azureBlobEnabled;
    private final BlobContainerClient blobContainerClient;

    @Autowired
    public MediaStorage(
            @Value("${app.media.upload-dir:uploads/media}") String uploadDir,
            @Value("${app.media.storage-provider:filesystem}") String storageProvider,
            ObjectProvider<BlobContainerClient> blobContainerClientProvider) {
        this.rootDir = Paths.get(uploadDir).toAbsolutePath().normalize();
        this.azureBlobEnabled = "azure-blob".equalsIgnoreCase(storageProvider);
        this.blobContainerClient = blobContainerClientProvider == null
                ? null
                : blobContainerClientProvider.getIfAvailable();
        if (azureBlobEnabled && this.blobContainerClient == null) {
            throw new IllegalStateException("Azure Blob media storage is enabled but its client is not configured");
        }
    }

    /** Kept for local unit tests and callers that explicitly want filesystem storage. */
    public MediaStorage(String uploadDir) {
        this(uploadDir, "filesystem", null);
    }

    public void store(String relativePath, InputStream content, long size, String contentType) throws IOException {
        String safePath = validateObjectPath(relativePath);
        if (content == null || size < 0) {
            throw new IllegalArgumentException("Media content and a non-negative size are required");
        }

        if (azureBlobEnabled) {
            BlobClient blob = blobContainerClient.getBlobClient(safePath);
            try (InputStream input = content) {
                blob.upload(input, size, true);
                blob.setHttpHeaders(new BlobHttpHeaders().setContentType(contentType));
            } catch (RuntimeException ex) {
                try {
                    blob.deleteIfExists();
                } catch (RuntimeException cleanupError) {
                    ex.addSuppressed(cleanupError);
                }
                throw new IOException("Could not store media in Azure Blob Storage", ex);
            }
            return;
        }

        Path target = resolveLocalTarget(safePath);
        Files.createDirectories(target.getParent());
        try (InputStream input = content) {
            Files.copy(input, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    public Resource loadResource(String relativePath) throws IOException {
        String safePath = validateObjectPath(relativePath);
        if (azureBlobEnabled) {
            BlobClient blob = blobContainerClient.getBlobClient(safePath);
            try {
                if (!blob.exists()) {
                    throw new NoSuchFileException(safePath);
                }
            } catch (BlobStorageException ex) {
                if (ex.getStatusCode() == 404) {
                    throw new NoSuchFileException(safePath);
                }
                throw new IOException("Could not access media in Azure Blob Storage", ex);
            }
            String fileName = Paths.get(safePath).getFileName().toString();
            return new AbstractResource() {
                @Override
                public String getDescription() {
                    return "Azure Blob media: " + safePath;
                }

                @Override
                public String getFilename() {
                    return fileName;
                }

                @Override
                public InputStream getInputStream() throws IOException {
                    try {
                        return blob.openInputStream();
                    } catch (BlobStorageException ex) {
                        if (ex.getStatusCode() == 404) {
                            throw new NoSuchFileException(safePath);
                        }
                        throw new IOException("Could not read media from Azure Blob Storage", ex);
                    }
                }
            };
        }

        Path target = resolveLocalTarget(safePath);
        if (!Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS)) {
            throw new NoSuchFileException(safePath);
        }
        return new FileSystemResource(target);
    }

    public boolean deleteIfExists(String relativePath) throws IOException {
        validateRelativePath(relativePath);

        if (azureBlobEnabled) {
            try {
                return blobContainerClient.getBlobClient(relativePath).deleteIfExists();
            } catch (RuntimeException ex) {
                throw new IOException("Could not delete media from Azure Blob Storage", ex);
            }
        }

        Path realRoot = getSafeRootDir();
        Path target = realRoot.resolve(relativePath).normalize();

        if (!target.startsWith(realRoot)) {
            throw new SecurityException("Target path escapes upload root");
        }

        // Check each component along the path for symlinks
        Path current = realRoot;
        for (Path segment : realRoot.relativize(target)) {
            current = current.resolve(segment);
            if (Files.isSymbolicLink(current)) {
                throw new SecurityException("Symbolic link detected in path");
            }
        }

        if (Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
            Path realTarget = target.toRealPath(LinkOption.NOFOLLOW_LINKS);
            if (!realTarget.startsWith(realRoot)) {
                throw new SecurityException("Real path escapes upload root");
            }
        }

        return Files.deleteIfExists(target);
    }

    private String validateObjectPath(String relativePath) {
        if (relativePath == null || relativePath.isBlank() || relativePath.contains("\\")
                || relativePath.startsWith("/") || Paths.get(relativePath).isAbsolute()) {
            throw new IllegalArgumentException("Invalid media path");
        }
        if (!relativePath.startsWith(ALLOWED_CATEGORY_PREFIX)
                && !relativePath.startsWith(ARTICLES_CATEGORY_PREFIX)) {
            throw new IllegalArgumentException("Unsupported media category");
        }
        if (relativePath.contains("..") || relativePath.contains("/./")
                || relativePath.startsWith("./") || relativePath.endsWith("/.")) {
            throw new IllegalArgumentException("Dot traversal is not allowed");
        }
        String normalized = Paths.get(relativePath).normalize().toString().replace('\\', '/');
        if (!normalized.equals(relativePath)) {
            throw new IllegalArgumentException("Media path is not normalized");
        }
        return normalized;
    }

    private Path resolveLocalTarget(String safePath) throws IOException {
        Path realRoot = getSafeRootDir();
        Path target = realRoot.resolve(safePath).normalize();
        if (!target.startsWith(realRoot)) {
            throw new SecurityException("Target path escapes upload root");
        }
        Path current = realRoot;
        for (Path segment : realRoot.relativize(target)) {
            current = current.resolve(segment);
            if (Files.isSymbolicLink(current)) {
                throw new SecurityException("Symbolic link detected in path");
            }
        }
        if (Files.exists(target, LinkOption.NOFOLLOW_LINKS)
                && !target.toRealPath(LinkOption.NOFOLLOW_LINKS).startsWith(realRoot)) {
            throw new SecurityException("Real path escapes upload root");
        }
        return target;
    }

    private void validateRelativePath(String relativePath) {
        if (relativePath == null || relativePath.isBlank()) {
            throw new IllegalArgumentException("Relative path must not be null or blank");
        }
        if (relativePath.contains("\\")) {
            throw new IllegalArgumentException("Backslashes are not allowed in relative path");
        }
        if (relativePath.startsWith("/") || Paths.get(relativePath).isAbsolute()) {
            throw new IllegalArgumentException("Absolute paths are not allowed");
        }
        if (!relativePath.startsWith(ALLOWED_CATEGORY_PREFIX)) {
            throw new IllegalArgumentException("Only paths under doctor-verifications category are allowed");
        }
        if (relativePath.contains("..") || relativePath.contains("/./") || relativePath.startsWith("./") || relativePath.endsWith("/.")) {
            throw new IllegalArgumentException("Dot traversal is not allowed");
        }
        String normalizedStr = Paths.get(relativePath).normalize().toString().replace('\\', '/');
        if (!normalizedStr.equals(relativePath)) {
            throw new IllegalArgumentException("Relative path is not normalized");
        }
    }

    private Path getSafeRootDir() throws IOException {
        if (!Files.exists(rootDir)) {
            Files.createDirectories(rootDir);
        }
        return rootDir.toRealPath();
    }
}
