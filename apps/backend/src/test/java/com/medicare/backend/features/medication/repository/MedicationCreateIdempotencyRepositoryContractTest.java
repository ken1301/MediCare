package com.medicare.backend.features.medication.repository;

import com.medicare.backend.features.medication.dto.request.CreateMedicationRequest;
import com.medicare.backend.features.medication.service.impl.MedicationServiceImpl;
import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;

class MedicationCreateIdempotencyRepositoryContractTest {

    @Test
    void claimUsesPostgresConflictGuardForUserProfileAndLineKey() throws Exception {
        Method claim = MedicationCreateIdempotencyRecordRepository.class.getMethod(
                "tryClaim", Long.class, Long.class, String.class, String.class);
        String sql = claim.getAnnotation(Query.class).value().toLowerCase().replaceAll("\\s+", " ");

        assertTrue(claim.isAnnotationPresent(Modifying.class));
        assertTrue(sql.contains("on conflict (user_id, health_profile_id, key_hash) do nothing"));
    }

    @Test
    void migrationEnforcesSameScopeAndKeepsOnlyResourceReference() throws IOException {
        try (InputStream stream = getClass().getClassLoader()
                .getResourceAsStream("db/migration/V49__add_medication_create_idempotency.sql")) {
            assertTrue(stream != null, "V49 migration should be available to the test runtime");
            String migration = new String(stream.readAllBytes(), StandardCharsets.UTF_8)
                    .toLowerCase().replaceAll("\\s+", " ");
            assertTrue(migration.contains("unique (user_id, health_profile_id, key_hash)"));
            assertTrue(migration.contains("medication_id bigint references medications (id) on delete set null"));
            assertFalse(migration.contains("response_json"));
        }
    }

    @Test
    void medicationCreationMethodIsTransactionalWithTheClaim() throws Exception {
        Method create = MedicationServiceImpl.class.getMethod(
                "createMedication", Long.class, CreateMedicationRequest.class, String.class);
        assertTrue(create.isAnnotationPresent(Transactional.class));
    }
}
