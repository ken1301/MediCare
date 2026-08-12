package com.carenest.backend.features.medication.job;

import com.carenest.backend.features.medication.entity.MedicationLog;
import com.carenest.backend.features.medication.enums.MedicationLogStatus;
import com.carenest.backend.features.medication.repository.MedicationLogRepository;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MedicationReminderJobTest {

    @Mock
    private MedicationLogRepository medicationLogRepository;

    @Mock
    private MedicationReminderProcessor reminderProcessor;

    private SimpleMeterRegistry meterRegistry;
    private MedicationReminderJob job;

    @BeforeEach
    void setUp() {
        meterRegistry = new SimpleMeterRegistry();
        job = new MedicationReminderJob(medicationLogRepository, reminderProcessor, meterRegistry);
    }

    @Test
    void oneLogFailureDoesNotPoisonTheRemainingBatch() {
        MedicationLog first = log(1L);
        MedicationLog second = log(2L);
        when(medicationLogRepository.findUpcomingUnnotifiedActiveProfileLogs(
                eq(MedicationLogStatus.PENDING), any(Instant.class), any(Instant.class)))
                .thenReturn(List.of(first, second));
        doThrow(new IllegalStateException("first failed"))
                .when(reminderProcessor).process(1L);

        job.scanAndRemindMedications();

        verify(reminderProcessor).process(1L);
        verify(reminderProcessor).process(2L);

        assertEquals(1, meterRegistry.get("carenest.scheduler.job.execution")
                .tag("job", "medication_reminder")
                .tag("outcome", "success")
                .timer().count());
        assertEquals(1, meterRegistry.get("carenest.scheduler.batch.size")
                .tag("job", "medication_reminder")
                .summary().count());
        assertEquals(2.0, meterRegistry.get("carenest.scheduler.batch.size")
                .tag("job", "medication_reminder")
                .summary().totalAmount());
        assertEquals(1.0, meterRegistry.get("carenest.scheduler.items")
                .tag("job", "medication_reminder")
                .tag("outcome", "completed")
                .counter().count());
        assertEquals(1.0, meterRegistry.get("carenest.scheduler.items")
                .tag("job", "medication_reminder")
                .tag("outcome", "failed")
                .counter().count());
    }

    @Test
    void repositoryQueryFailurePropagatesAndRecordsTimerFailure() {
        RuntimeException failure = new RuntimeException("Database error");
        when(medicationLogRepository.findUpcomingUnnotifiedActiveProfileLogs(
                eq(MedicationLogStatus.PENDING), any(Instant.class), any(Instant.class)))
                .thenThrow(failure);

        assertEquals(failure, assertThrows(RuntimeException.class, job::scanAndRemindMedications));

        assertEquals(1, meterRegistry.get("carenest.scheduler.job.execution")
                .tag("job", "medication_reminder")
                .tag("outcome", "failure")
                .timer().count());
        assertNull(meterRegistry.find("carenest.scheduler.batch.size").summary());
        assertNull(meterRegistry.find("carenest.scheduler.items").counter());
    }

    private MedicationLog log(Long id) {
        MedicationLog logItem = new MedicationLog();
        logItem.setId(id);
        return logItem;
    }
}
