package com.medicare.backend.features.medication.entity;

import jakarta.persistence.Table;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

class MedicationLogUniquenessContractTest {

    @Test
    void medicationLogsDeclareUniqueMedicationAndScheduledTimePair() {
        Table table = MedicationLog.class.getAnnotation(Table.class);

        assertEquals("medication_logs", table.name());
        assertEquals(1, table.uniqueConstraints().length);
        assertEquals(
                "uk_medication_logs_medication_scheduled_time",
                table.uniqueConstraints()[0].name()
        );
        assertArrayEquals(
                new String[]{"medication_id", "scheduled_time"},
                table.uniqueConstraints()[0].columnNames()
        );
    }
}
