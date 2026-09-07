package com.medicare.backend.features.community;

import com.medicare.backend.features.community.enums.GroupRole;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CommunityModeratorRoleMigrationContractTest {

    private static final String MIGRATION =
            "/db/migration/V34__allow_moderator_group_memberships.sql";

    @Test
    void domainRoleAndPostgresConstraintBothIncludeModerator() throws IOException {
        String sql = readMigration().replaceAll("\\s+", " ");

        assertEquals("MODERATOR", GroupRole.MODERATOR.name());
        assertTrue(sql.contains("DROP CONSTRAINT IF EXISTS user_group_memberships_group_role_check"));
        assertTrue(sql.contains("ADD CONSTRAINT user_group_memberships_group_role_check"));
        assertTrue(sql.contains("group_role IN ('MEMBER', 'MODERATOR', 'HOST')"));
    }

    private String readMigration() throws IOException {
        try (InputStream input = getClass().getResourceAsStream(MIGRATION)) {
            assertNotNull(input, "V34 migration must be available on the test classpath");
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}