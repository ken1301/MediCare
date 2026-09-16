package com.medicare.backend.features.booking;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BookingScheduleInvariantMigrationContractTest {

    private static final String MIGRATION =
            "/db/migration/V40__enforce_unique_doctor_schedule_slots.sql";

    @Test
    void migrationRepairsDuplicateActiveSlotsBeforeAddingPartialUniqueIndex() throws IOException {
        String sql = readMigration().replaceAll("\\s+", " ").toLowerCase();

        int repair = sql.indexOf("update booking_requests br");
        int uniqueIndex = sql.indexOf(
                "create unique index if not exists ux_booking_requests_doctor_schedule_slot");

        assertTrue(repair >= 0);
        assertTrue(uniqueIndex > repair);
        assertTrue(sql.contains("partition by br.doctor_id, br.scheduled_at"));
        assertTrue(sql.contains("row_number() over"));
        assertTrue(sql.contains("status = 'cancelled'"));
        assertTrue(sql.contains("cancellation_reason"));
        assertTrue(sql.contains("status in ('approved', 'active', 'restricted')"));
        assertTrue(sql.contains("where scheduled_at is not null"));
        assertTrue(!sql.contains("delete from appointments"));
        assertTrue(!sql.contains("delete from booking_requests"));
    }

    private String readMigration() throws IOException {
        try (InputStream input = getClass().getResourceAsStream(MIGRATION)) {
            assertNotNull(input, "V40 migration must be available on the test classpath");
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
