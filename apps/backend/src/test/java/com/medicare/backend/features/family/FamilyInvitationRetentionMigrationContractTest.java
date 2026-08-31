package com.medicare.backend.features.family;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FamilyInvitationRetentionMigrationContractTest {

    private static final String MIGRATION = "/db/migration/V30__add_family_invitation_retention.sql";

    @Test
    void migrationBackfillsExpiryAndAllowsExpiredState() throws IOException {
        String sql = readMigration().replaceAll("\\s+", " ");

        assertTrue(sql.contains("ADD COLUMN expires_at timestamptz"));
        assertTrue(sql.contains("created_at + INTERVAL '7 days'"));
        assertTrue(sql.contains("ALTER COLUMN expires_at SET NOT NULL"));
        assertTrue(sql.contains("'PENDING', 'ACCEPTED', 'REJECTED', 'CANCELLED', 'EXPIRED'"));
        assertTrue(sql.contains("idx_family_invitations_status_expiry"));
    }

    private String readMigration() throws IOException {
        try (InputStream input = getClass().getResourceAsStream(MIGRATION)) {
            assertNotNull(input, "V30 migration must be available on the test classpath");
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}