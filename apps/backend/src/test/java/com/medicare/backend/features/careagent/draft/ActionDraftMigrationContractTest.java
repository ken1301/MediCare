package com.medicare.backend.features.careagent.draft;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class ActionDraftMigrationContractTest {

    @Test
    void draftsFollowTheirOwnerAndKeepResultsAfterPurging() throws Exception {
        String migration = Files.readString(Path.of(
                "src/main/resources/db/migration/V55__add_action_drafts.sql"));

        assertTrue(migration.contains("CREATE TABLE action_drafts"));
        assertTrue(migration.contains("REFERENCES users (id) ON DELETE CASCADE"));
        assertTrue(migration.contains("REFERENCES health_profiles (id) ON DELETE CASCADE"));
        assertTrue(migration.contains("REFERENCES families (id) ON DELETE SET NULL"));
        assertTrue(migration.contains("IN ('PENDING', 'CONFIRMED', 'CANCELLED', 'EXPIRED')"));
        assertTrue(migration.contains("IN ('MEDICATION_BATCH', 'FOLLOW_UP_BOOKING')"));
        assertTrue(migration.contains("result_ids jsonb NOT NULL DEFAULT '[]'::jsonb"));
    }
}
