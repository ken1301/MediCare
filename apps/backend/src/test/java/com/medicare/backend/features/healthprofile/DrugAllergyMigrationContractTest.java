package com.medicare.backend.features.healthprofile;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class DrugAllergyMigrationContractTest {

    @Test
    void existingProfilesStartAsNotDeclaredAndAllergiesFollowTheProfile() throws Exception {
        String migration = Files.readString(Path.of(
                "src/main/resources/db/migration/V54__add_structured_drug_allergies.sql"));

        assertTrue(migration.contains("drug_allergy_status varchar(20) NOT NULL DEFAULT 'NOT_DECLARED'"));
        assertTrue(migration.contains("IN ('NOT_DECLARED', 'NONE', 'DECLARED')"));
        assertTrue(migration.contains("CREATE TABLE health_profile_drug_allergies"));
        assertTrue(migration.contains("REFERENCES health_profiles (id) ON DELETE CASCADE"));
        assertTrue(migration.contains("UNIQUE (health_profile_id, kind, catalog_key)"));
        assertTrue(migration.contains("kind IN ('INGREDIENT', 'GROUP')"));
    }
}
