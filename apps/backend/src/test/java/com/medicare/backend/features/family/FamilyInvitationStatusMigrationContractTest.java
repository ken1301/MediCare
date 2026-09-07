package com.medicare.backend.features.family;

import com.medicare.backend.features.family.enums.InvitationStatus;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FamilyInvitationStatusMigrationContractTest {

    private static final String MIGRATION =
            "/db/migration/V35__allow_terminal_family_invitation_statuses.sql";

    @Test
    void invitationLifecycleAndPostgresConstraintBothIncludeTerminalStatuses() throws IOException {
        String sql = readMigration().replaceAll("\\s+", " ");

        assertEquals("CANCELLED", InvitationStatus.CANCELLED.name());
        assertEquals("EXPIRED", InvitationStatus.EXPIRED.name());
        assertTrue(sql.contains("DROP CONSTRAINT IF EXISTS family_invitations_status_check"));
        assertTrue(sql.contains("ADD CONSTRAINT family_invitations_status_check"));
        assertTrue(sql.contains(
                "status IN ('PENDING', 'ACCEPTED', 'REJECTED', 'CANCELLED', 'EXPIRED')"));
    }

    private String readMigration() throws IOException {
        try (InputStream input = getClass().getResourceAsStream(MIGRATION)) {
            assertNotNull(input, "V35 migration must be available on the test classpath");
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}