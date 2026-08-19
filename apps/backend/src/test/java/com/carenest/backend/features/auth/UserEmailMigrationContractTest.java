package com.carenest.backend.features.auth;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UserEmailMigrationContractTest {
    private static final String MIGRATION = "/db/migration/V18__canonicalize_user_emails.sql";

    @Test
    void migrationStopsOnCanonicalCollisionsBeforeUpdatingAndConstraining() throws IOException {
        String sql = readMigration().replaceAll("\\s+", " ");
        int collisionGuard = sql.indexOf("HAVING count(*) > 1");
        int update = sql.indexOf("UPDATE users SET email = lower(btrim(email))");
        int constraint = sql.indexOf("ADD CONSTRAINT ck_users_email_canonical");

        assertTrue(collisionGuard >= 0);
        assertTrue(update > collisionGuard);
        assertTrue(constraint > update);
        assertTrue(sql.contains("CHECK (email = lower(btrim(email)))"));
    }

    private String readMigration() throws IOException {
        try (InputStream input = getClass().getResourceAsStream(MIGRATION)) {
            assertNotNull(input, "V18 migration must be available on the test classpath");
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
