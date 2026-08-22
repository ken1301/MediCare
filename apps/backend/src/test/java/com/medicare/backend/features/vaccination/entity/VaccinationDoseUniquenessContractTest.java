package com.medicare.backend.features.vaccination.entity;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertTrue;

class VaccinationDoseUniquenessContractTest {

    private static final String MIGRATION = "/db/migration/V15__add_vaccination_dose_uniqueness.sql";

    @Test
    void migrationEnforcesOneDoseNumberPerVaccinationRecordWithDuplicatePrecheck() throws IOException {
        String sql;
        try (InputStream resource = getClass().getResourceAsStream(MIGRATION)) {
            assertTrue(resource != null, "V15 vaccination dose uniqueness migration must exist");
            sql = new String(resource.readAllBytes(), StandardCharsets.UTF_8);
        }

        assertTrue(sql.contains("ux_vaccination_doses_record_dose_number"));
        assertTrue(sql.contains("vaccination_record_id, dose_number"));
        assertTrue(sql.contains("HAVING COUNT(*) > 1"));
        assertTrue(sql.contains("duplicate record and dose number pairs exist"));
        assertTrue(sql.contains("schemaname = current_schema()"));
    }
}
