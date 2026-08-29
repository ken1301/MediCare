package com.medicare.backend.features.medication.job;

import com.medicare.backend.features.medication.entity.MedicationLog;
import com.medicare.backend.features.medication.enums.MedicationLogStatus;
import com.medicare.backend.features.medication.repository.MedicationLogRepository;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.mockito.ArgumentCaptor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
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

        assertEquals(1, meterRegistry.get("medicare.scheduler.job.execution")
                .tag("job", "medication_reminder")
                .tag("outcome", "success")
                .timer().count());
        assertEquals(1, meterRegistry.get("medicare.scheduler.batch.size")
                .tag("job", "medication_reminder")
                .summary().count());
        assertEquals(2.0, meterRegistry.get("medicare.scheduler.batch.size")
                .tag("job", "medication_reminder")
                .summary().totalAmount());
        assertEquals(1.0, meterRegistry.get("medicare.scheduler.items")
                .tag("job", "medication_reminder")
                .tag("outcome", "completed")
                .counter().count());
        assertEquals(1.0, meterRegistry.get("medicare.scheduler.items")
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

        assertEquals(1, meterRegistry.get("medicare.scheduler.job.execution")
                .tag("job", "medication_reminder")
                .tag("outcome", "failure")
                .timer().count());
        assertNull(meterRegistry.find("medicare.scheduler.batch.size").summary());
        assertNull(meterRegistry.find("medicare.scheduler.items").counter());
    }

    @Test
    void scanAndRemindMedicationsQueriesLookbackAndLookaheadWindow() {
        Instant beforeInvocation = Instant.now();
        when(medicationLogRepository.findUpcomingUnnotifiedActiveProfileLogs(
                eq(MedicationLogStatus.PENDING), any(Instant.class), any(Instant.class)))
                .thenReturn(List.of());

        job.scanAndRemindMedications();

        Instant afterInvocation = Instant.now();

        ArgumentCaptor<Instant> startCaptor = ArgumentCaptor.forClass(Instant.class);
        ArgumentCaptor<Instant> endCaptor = ArgumentCaptor.forClass(Instant.class);

        verify(medicationLogRepository).findUpcomingUnnotifiedActiveProfileLogs(
                eq(MedicationLogStatus.PENDING), startCaptor.capture(), endCaptor.capture());

        Instant start = startCaptor.getValue();
        Instant end = endCaptor.getValue();

        long startDiffSeconds = ChronoUnit.SECONDS.between(start, beforeInvocation);
        long endDiffSeconds = ChronoUnit.SECONDS.between(afterInvocation, end);

        assertTrue(startDiffSeconds >= 870 && startDiffSeconds <= 930,
                "Start instant should be roughly 15 minutes before invocation instant");
        assertTrue(endDiffSeconds >= 870 && endDiffSeconds <= 930,
                "End instant should be roughly 15 minutes after invocation instant");
    }

    private MedicationLog log(Long id) {
        MedicationLog logItem = new MedicationLog();
        logItem.setId(id);
        return logItem;
    }
}
