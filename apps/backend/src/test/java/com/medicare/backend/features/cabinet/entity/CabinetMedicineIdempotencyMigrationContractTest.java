package com.medicare.backend.features.cabinet.entity;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CabinetMedicineIdempotencyMigrationContractTest {

    private static final String MIGRATION_PATH = "/db/migration/V32__add_cabinet_medicine_idempotency_records.sql";

    @Test
    void migrationScriptPreservesIdempotencyStorageContract() throws IOException {
        String sql;
        try (InputStream input = getClass().getResourceAsStream(MIGRATION_PATH)) {
            assertNotNull(input, "Migration V32 must be available on the test classpath");
            sql = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }

        assertTrue(sql.contains("CREATE TABLE IF NOT EXISTS cabinet_medicine_idempotency_records"));
        assertTrue(sql.contains("REFERENCES users(id)"));
        assertTrue(sql.contains("REFERENCES medicine_cabinets(id)"));
        assertTrue(sql.contains("UNIQUE (user_id, key_hash)"));
        assertTrue(sql.contains("CHECK (status IN ('IN_PROGRESS', 'COMPLETED'))"));
        assertTrue(sql.contains("idx_cabinet_medicine_idempotency_expires_at"));
        assertFalse(sql.toUpperCase().contains("DROP TABLE"));
        assertFalse(sql.toUpperCase().contains("DROP COLUMN"));
    }
}
