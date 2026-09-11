package com.medicare.backend.features.healthprofile;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HealthProfileDataMigrationContractTest {
    private static final String ORIGINAL_MIGRATION = "/db/migration/V20__enforce_health_profile_and_growth_record_uniqueness.sql";
    private static final String PROFILE_REPAIR_MIGRATION = "/db/migration/V37__archive_duplicate_personal_profiles.sql";
    private static final String ANONYMIZED_PROFILE_MIGRATION = "/db/migration/V39__allow_anonymized_ownerless_health_profiles.sql";

    @Test
    void originalMigrationRetainsFailClosedProfileUniquenessContract() throws IOException {
        String sql = readMigration(ORIGINAL_MIGRATION).replaceAll("\\s+", " ");
        int profileGuard = sql.indexOf("Cannot add personal profile uniqueness");
        int profileIndex = sql.indexOf("ux_health_profiles_user_standalone");
        int growthRepair = sql.indexOf("Keep the oldest id");
        int growthDelete = sql.indexOf("DELETE FROM growth_records");
        int growthIndex = sql.indexOf("ux_growth_records_profile_record_date");

        assertTrue(profileGuard >= 0);
        assertTrue(sql.contains("RAISE EXCEPTION"));
        assertTrue(profileIndex > profileGuard);
        assertTrue(growthRepair >= 0);
        assertTrue(growthDelete > growthRepair);
        assertTrue(growthIndex > growthDelete);
        assertTrue(sql.contains("SELECT MIN(id)"));
        assertTrue(sql.contains("ORDER BY updated_at DESC, id DESC"));
        assertTrue(sql.contains("bmi = CASE"));
        assertTrue(sql.contains("ON growth_records (health_profile_id, record_date)"));
    }

    @Test
    void followUpMigrationArchivesDuplicatePersonalProfilesBeforeNewWrites() throws IOException {
        String sql = readMigration(PROFILE_REPAIR_MIGRATION).replaceAll("\\s+", " ");
        assertTrue(sql.contains("ORDER BY created_at ASC, id ASC"));
        assertTrue(sql.contains("profile_privacy_grants"));
        assertTrue(sql.contains("deleted_at = COALESCE(deleted_at, NOW())"));
        assertTrue(sql.contains("family_id IS NULL AND deleted_at IS NULL"));
    }

    @Test
    void anonymizedProfileMigrationAllowsOnlyDeletedOwnerlessProfiles() throws IOException {
        String sql = readMigration(ANONYMIZED_PROFILE_MIGRATION).replaceAll("\\s+", " ");
        assertTrue(sql.contains("DROP CONSTRAINT IF EXISTS chk_health_profiles_ownership"));
        assertTrue(sql.contains("deleted_at IS NOT NULL OR user_id IS NOT NULL"));
        assertTrue(sql.contains("family_id IS NOT NULL AND is_child IS TRUE"));
        assertTrue(sql.contains("VALIDATE CONSTRAINT chk_health_profiles_ownership"));
    }

    private String readMigration(String migration) throws IOException {
        try (InputStream input = getClass().getResourceAsStream(migration)) {
            assertNotNull(input, "Migration must be available on the test classpath: " + migration);
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
