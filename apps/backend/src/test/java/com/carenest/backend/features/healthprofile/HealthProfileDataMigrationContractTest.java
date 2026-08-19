package com.carenest.backend.features.healthprofile;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HealthProfileDataMigrationContractTest {
    private static final String MIGRATION = "/db/migration/V20__enforce_health_profile_and_growth_record_uniqueness.sql";

    @Test
    void migrationGuardsLegacyDuplicatesBeforeCreatingUniqueIndexes() throws IOException {
        String sql = readMigration().replaceAll("\\s+", " ");
        int profileDuplicateGuard = sql.indexOf("duplicate active personal profiles exist");
        int profileIndex = sql.indexOf("ux_health_profiles_user_standalone");
        int growthDuplicateGuard = sql.indexOf("duplicate profile and record date pairs exist");
        int growthIndex = sql.indexOf("ux_growth_records_profile_record_date");

        assertTrue(profileDuplicateGuard >= 0);
        assertTrue(profileIndex > profileDuplicateGuard);
        assertTrue(growthDuplicateGuard >= 0);
        assertTrue(growthIndex > growthDuplicateGuard);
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
