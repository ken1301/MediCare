package com.medicare.backend.features.media.storage;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.Paths;

@Component
public class MediaStorage {

    private static final Logger log = LoggerFactory.getLogger(MediaStorage.class);
    private static final String ALLOWED_CATEGORY_PREFIX = "doctor-verifications/";

    private final Path rootDir;

    public MediaStorage(@Value("${app.media.upload-dir:uploads/media}") String uploadDir) {
        this.rootDir = Paths.get(uploadDir).toAbsolutePath().normalize();
    }

    public boolean deleteIfExists(String relativePath) throws IOException {
        validateRelativePath(relativePath);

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
