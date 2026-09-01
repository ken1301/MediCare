package com.medicare.backend.features.healthprofile;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HealthProfileDataMigrationContractTest {
    private static final String MIGRATION = "/db/migration/V20__enforce_health_profile_and_growth_record_uniqueness.sql";

    @Test
    void migrationRepairsLegacyGrowthDuplicatesBeforeCreatingUniqueIndexes() throws IOException {
        String sql = readMigration().replaceAll("\\s+", " ");
        int profileArchive = sql.indexOf("deleted_at = COALESCE(deleted_at, NOW())");
        int profileIndex = sql.indexOf("ux_health_profiles_user_standalone");
        int growthRepair = sql.indexOf("Keep the oldest id");
        int growthDelete = sql.indexOf("DELETE FROM growth_records");
        int growthIndex = sql.indexOf("ux_growth_records_profile_record_date");

        assertTrue(profileArchive >= 0);
        assertTrue(profileIndex > profileArchive);
        assertTrue(growthRepair >= 0);
        assertTrue(growthDelete > growthRepair);
        assertTrue(growthIndex > growthDelete);
        assertTrue(sql.contains("SELECT MIN(id)"));
        assertTrue(sql.contains("ORDER BY updated_at DESC, id DESC"));
        assertTrue(sql.contains("bmi = CASE"));
        assertTrue(sql.contains("ORDER BY created_at ASC, id ASC"));
        assertTrue(sql.contains("family_id IS NULL AND deleted_at IS NULL"));
        assertTrue(sql.contains("ON growth_records (health_profile_id, record_date)"));
    }

    private String readMigration() throws IOException {
        try (InputStream input = getClass().getResourceAsStream(MIGRATION)) {
            assertNotNull(input, "V20 migration must be available on the test classpath");
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
