package com.medicare.backend.features.auth;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GooglePasswordMigrationContractTest {
    private static final String MIGRATION = "/db/migration/V41__allow_passwordless_google_users.sql";

    @Test
    void migrationAllowsGoogleUsersWithoutWeakeningLocalPasswordInvariant() throws IOException {
        String sql = readMigration().replaceAll("\\s+", " ");

        assertTrue(sql.contains("ALTER COLUMN password_hash DROP NOT NULL"));
        assertTrue(sql.contains("ADD CONSTRAINT ck_users_local_password_required"));
        assertTrue(sql.contains("COALESCE(auth_provider, 'LOCAL') <> 'LOCAL'"));
        assertTrue(sql.contains("OR password_hash IS NOT NULL"));
    }

    private String readMigration() throws IOException {
        try (InputStream input = getClass().getResourceAsStream(MIGRATION)) {
            assertNotNull(input, "V41 migration must be available on the test classpath");
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
