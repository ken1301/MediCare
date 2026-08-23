package com.medicare.backend.features.media.job;

import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertTrue;

class MediaCleanupRetryMigrationContractTest {

    @Test
    void migrationAddsRetryStateAndIndexesForBothCleanupSources() throws Exception {
        try (InputStream stream = getClass().getResourceAsStream(
                "/db/migration/V27__add_cleanup_retry_state.sql")) {
            String sql = new String(stream.readAllBytes(), StandardCharsets.UTF_8);

            assertTrue(sql.contains("media_files"));
            assertTrue(sql.contains("doctor_verifications"));
            assertTrue(sql.contains("cleanup_attempts"));
            assertTrue(sql.contains("cleanup_last_attempt_at"));
            assertTrue(sql.contains("idx_media_files_cleanup_retry"));
            assertTrue(sql.contains("idx_doctor_verifications_cleanup_retry"));
        }
    }
}