package com.medicare.backend.features.vaccination.entity;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertTrue;

class VaccinationRecordUniquenessContractTest {

    private static final String MIGRATION = "/db/migration/V14__add_vaccination_record_uniqueness.sql";

    @Test
    void migrationEnforcesCaseInsensitiveUniquenessWithDuplicatePrecheck() throws IOException {
        String sql;
        try (InputStream resource = getClass().getResourceAsStream(MIGRATION)) {
            assertTrue(resource != null, "V14 vaccination uniqueness migration must exist");
            sql = new String(resource.readAllBytes(), StandardCharsets.UTF_8);
        }

        assertTrue(sql.contains("ux_vaccination_records_profile_vaccine_name"));
        assertTrue(sql.contains("lower(vaccine_name)"));
        assertTrue(sql.contains("HAVING COUNT(*) > 1"));
        assertTrue(sql.contains("duplicate normalized profile and vaccine pairs exist"));
        assertTrue(sql.contains("schemaname = current_schema()"));
    }
}
