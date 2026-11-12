package com.medicare.backend.features.booking;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import static org.junit.jupiter.api.Assertions.assertTrue;

class ConsultationThreadHealthProfileMigrationContractTest {

    @Test
    void migrationRejectsOrphanThreadsAndRequiresAProfileForEveryThread() throws IOException {
        String migration = read("V42__scope_consultation_threads_to_health_profiles.sql");

        assertTrue(migration.contains("LEFT JOIN booking_requests booking"));
        assertTrue(migration.contains("HAVING count(booking.id) = 0"));
        assertTrue(migration.contains("bool_or(booking.id IS NOT NULL AND booking.health_profile_id IS NULL)"));
        assertTrue(migration.contains("ALTER COLUMN health_profile_id SET NOT NULL"));
    }

    @Test
    void activeConsultationIndexUsesTheHealthProfileScope() throws IOException {
        String migration = read("V44__scope_active_consultation_uniqueness_to_health_profile.sql");

        assertTrue(migration.contains("DROP INDEX IF EXISTS ux_booking_requests_single_active_online_consultation"));
        assertTrue(migration.contains("ON booking_requests (patient_id, doctor_id, health_profile_id)"));
        assertTrue(migration.contains("request_type = 'ONLINE_CHAT'"));
        assertTrue(migration.contains("""
                CREATE UNIQUE INDEX ux_booking_requests_active_online_null_profile
                    ON booking_requests (patient_id, doctor_id)
                    WHERE request_type = 'ONLINE_CHAT'
                      AND status IN ('PENDING', 'APPROVED', 'ACTIVE', 'RESTRICTED')
                      AND health_profile_id IS NULL;
                """));
    }

    private String read(String filename) throws IOException {
        try (var input = new ClassPathResource("db/migration/" + filename).getInputStream()) {
            return new String(input.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n");
        }
    }
}
