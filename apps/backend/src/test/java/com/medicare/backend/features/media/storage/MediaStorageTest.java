package com.medicare.backend.features.media.storage;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class MediaStorageTest {

    @TempDir
    Path tempUploadDir;

    private MediaStorage mediaStorage;

    @BeforeEach
    void setUp() {
        mediaStorage = new MediaStorage(tempUploadDir.toString());
    }

    @Test
    void deleteIfExists_existingFile_deletesSuccessfullyAndReturnsTrue() throws IOException {
        Path targetFile = tempUploadDir.resolve("doctor-verifications/10/2026/08/test.jpg");
        Files.createDirectories(targetFile.getParent());
        Files.writeString(targetFile, "dummy content");
        assertThat(Files.exists(targetFile)).isTrue();

        boolean deleted = mediaStorage.deleteIfExists("doctor-verifications/10/2026/08/test.jpg");

        assertThat(deleted).isTrue();
        assertThat(Files.exists(targetFile)).isFalse();
    }

    @Test
    void storeAndLoadResource_localProviderPreservesContentAndFilename() throws IOException {
        byte[] content = new byte[]{1, 2, 3, 4};

        mediaStorage.store(
                "articles/2026/08/article-image.png",
                new ByteArrayInputStream(content),
                content.length,
                "image/png"
        );

        var resource = mediaStorage.loadResource("articles/2026/08/article-image.png");
        assertThat(resource.getFilename()).isEqualTo("article-image.png");
        try (var input = resource.getInputStream()) {
            assertThat(input.readAllBytes()).containsExactly(content);
        }
    }

    @Test
    void storeAndLoadResource_rejectsTraversalAndUnknownCategories() {
        assertThatThrownBy(() -> mediaStorage.store(
                "articles/../private/image.png",
                new ByteArrayInputStream(new byte[]{1}),
                1,
                "image/png"
        )).isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> mediaStorage.loadResource("other/2026/image.png"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void deleteIfExists_missingFile_returnsFalseIdempotently() throws IOException {
        boolean deleted = mediaStorage.deleteIfExists("doctor-verifications/10/2026/08/non-existent.png");
        assertThat(deleted).isFalse();
    }

    @Test
    void deleteIfExists_nullOrBlankPath_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> mediaStorage.deleteIfExists(null))
                .isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> mediaStorage.deleteIfExists(""))
                .isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> mediaStorage.deleteIfExists("   "))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void deleteIfExists_backslashPath_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> mediaStorage.deleteIfExists("doctor-verifications\\10\\2026\\08\\test.jpg"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void deleteIfExists_absolutePath_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> mediaStorage.deleteIfExists("/doctor-verifications/10/2026/08/test.jpg"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void deleteIfExists_wrongCategory_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> mediaStorage.deleteIfExists("avatars/10/2026/08/test.jpg"))
                .isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> mediaStorage.deleteIfExists("chat-attachments/10/2026/08/test.jpg"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void deleteIfExists_dotTraversal_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> mediaStorage.deleteIfExists("doctor-verifications/../etc/passwd"))
                .isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> mediaStorage.deleteIfExists("doctor-verifications/./test.jpg"))
                .isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> mediaStorage.deleteIfExists("doctor-verifications/10/../../escape.jpg"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void deleteIfExists_symlinkTarget_throwsSecurityExceptionWhereSupported() throws IOException {
        Path outsideFile = Files.createTempFile("outside", ".txt");
        Path link = tempUploadDir.resolve("doctor-verifications/link.jpg");
        Files.createDirectories(link.getParent());

        boolean symlinkCreated = false;
        try {
            Files.createSymbolicLink(link, outsideFile);
            symlinkCreated = true;
        } catch (UnsupportedOperationException | IOException | SecurityException ignored) {
            // OS / permission may not support symlinks without elevated privileges
        }

        assumeTrue(symlinkCreated, "Symlink creation not supported in current environment");

        assertThatThrownBy(() -> mediaStorage.deleteIfExists("doctor-verifications/link.jpg"))
                .isInstanceOf(SecurityException.class);

        Files.deleteIfExists(outsideFile);
    }
}
