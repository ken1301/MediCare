package com.medicare.backend.features.booking;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BookingQueueCapacityMigrationContractTest {

    @Test
    void v50RequiresCompleteQueueAssignmentAndReleasesCanceledNumbers() throws IOException {
        String migration = Files.readString(Path.of(
                "src/main/resources/db/migration/V50__booking_reschedule_and_shift_capacity.sql"));

        assertTrue(migration.contains("queue_number IS NOT NULL"));
        assertTrue(migration.contains("queue_date IS NOT NULL"));
        assertTrue(migration.contains("queue_shift IS NOT NULL"));
        assertTrue(migration.contains("status IN ('APPROVED', 'ACTIVE', 'RESTRICTED', 'COMPLETED')"));
        assertFalse(migration.contains("DELETE FROM booking_requests"));
        assertFalse(migration.contains("TRUNCATE"));
    }
}
