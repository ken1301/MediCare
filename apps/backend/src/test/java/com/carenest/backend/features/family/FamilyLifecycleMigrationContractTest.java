package com.carenest.backend.features.family;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FamilyLifecycleMigrationContractTest {
    private static final String MIGRATION = "/db/migration/V19__add_family_lifecycle_audit.sql";

    @Test
    void migrationAllowsCancelledInvitationsAndCreatesLifecycleAuditStorage() throws IOException {
        String sql = readMigration().replaceAll("\\s+", " ");
        int dropOldConstraint = sql.indexOf("DROP CONSTRAINT IF EXISTS family_invitations_status_check");
        int addNewConstraint = sql.indexOf("ADD CONSTRAINT family_invitations_status_check");
        int createAuditTable = sql.indexOf("CREATE TABLE family_lifecycle_audit_logs");

        assertTrue(dropOldConstraint >= 0);
        assertTrue(addNewConstraint > dropOldConstraint);
        assertTrue(sql.contains("'PENDING', 'ACCEPTED', 'REJECTED', 'CANCELLED'"));
        assertTrue(createAuditTable > addNewConstraint);
        assertTrue(sql.contains("actor_user_id bigint NOT NULL REFERENCES users(id)"));
        assertTrue(sql.contains("action varchar(40) NOT NULL"));
    }

    private String readMigration() throws IOException {
        try (InputStream input = getClass().getResourceAsStream(MIGRATION)) {
            assertNotNull(input, "V19 migration must be available on the test classpath");
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
