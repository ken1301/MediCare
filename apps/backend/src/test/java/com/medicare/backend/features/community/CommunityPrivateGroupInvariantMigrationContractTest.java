package com.medicare.backend.features.community;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CommunityPrivateGroupInvariantMigrationContractTest {

    private static final String MIGRATION =
            "/db/migration/V33__enforce_one_private_group_per_lead_doctor.sql";

    @Test
    void migrationFailsClosedOnExistingDuplicatesAndAddsPartialUniqueIndex() throws IOException {
        String sql = readMigration().replaceAll("\\s+", " ");

        int duplicateGuard = sql.indexOf("RAISE EXCEPTION");
        int uniqueIndex = sql.indexOf("CREATE UNIQUE INDEX IF NOT EXISTS ux_chat_groups_private_lead_doctor");

        assertTrue(duplicateGuard >= 0);
        assertTrue(uniqueIndex > duplicateGuard);
        assertTrue(sql.contains("GROUP BY lead_doctor_id"));
        assertTrue(sql.contains("HAVING COUNT(*) > 1"));
        assertTrue(sql.contains("WHERE is_private IS TRUE AND lead_doctor_id IS NOT NULL"));
        assertTrue(sql.contains("reconcile data before applying V33"));
        assertTrue(!sql.contains("DELETE FROM public.chat_groups"));
    }

    private String readMigration() throws IOException {
        try (InputStream input = getClass().getResourceAsStream(MIGRATION)) {
            assertNotNull(input, "V33 migration must be available on the test classpath");
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}