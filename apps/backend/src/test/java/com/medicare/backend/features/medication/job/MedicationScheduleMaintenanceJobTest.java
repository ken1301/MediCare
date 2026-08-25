package com.medicare.backend.features.medication.job;

import com.medicare.backend.features.medication.service.MedicationService;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.scheduling.annotation.Scheduled;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class MedicationScheduleMaintenanceJobTest {

    @Mock
    private MedicationService medicationService;

    private MedicationScheduleMaintenanceJob job;
    private SimpleMeterRegistry meterRegistry;

    @BeforeEach
    void setUp() {
        meterRegistry = new SimpleMeterRegistry();
        job = new MedicationScheduleMaintenanceJob(medicationService, meterRegistry);
    }

    @Test
    void delegatesToServiceAndRecordsSuccess() {
        job.maintainOpenEndedMedicationSchedules();

        verify(medicationService).maintainOpenEndedMedicationSchedules();
        assertEquals(1, meterRegistry.get("medicare.scheduler.job.execution")
                .tag("job", "medication_schedule_maintenance")
                .tag("outcome", "success")
                .timer().count());
    }

    @Test
    void recordsFailureAndPropagatesServiceError() {
        RuntimeException failure = new RuntimeException("maintenance failed");
        doThrow(failure).when(medicationService).maintainOpenEndedMedicationSchedules();

        RuntimeException thrown = org.junit.jupiter.api.Assertions.assertThrows(
                RuntimeException.class, job::maintainOpenEndedMedicationSchedules);

        assertEquals(failure, thrown);
        assertEquals(1, meterRegistry.get("medicare.scheduler.job.execution")
                .tag("job", "medication_schedule_maintenance")
                .tag("outcome", "failure")
                .timer().count());
    }

    @Test
    void runsDailyAtQuarterPastMidnightInBusinessTimezone() throws NoSuchMethodException {
        Method method = MedicationScheduleMaintenanceJob.class
                .getMethod("maintainOpenEndedMedicationSchedules");
        Scheduled scheduled = method.getAnnotation(Scheduled.class);

        assertNotNull(scheduled);
        assertEquals("0 15 0 * * *", scheduled.cron());
        assertEquals("Asia/Ho_Chi_Minh", scheduled.zone());
    }
}