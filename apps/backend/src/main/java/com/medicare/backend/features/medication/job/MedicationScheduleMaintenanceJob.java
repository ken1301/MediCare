package com.medicare.backend.features.medication.job;

import com.medicare.backend.features.medication.service.MedicationService;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class MedicationScheduleMaintenanceJob {

    private static final String JOB_NAME = "medication_schedule_maintenance";

    private final MedicationService medicationService;
    private final MeterRegistry meterRegistry;

    @Scheduled(cron = "0 15 0 * * *", zone = "Asia/Ho_Chi_Minh")
    public void maintainOpenEndedMedicationSchedules() {
        Timer.Sample sample = Timer.start(meterRegistry);
        String outcome = "failure";
        try {
            medicationService.maintainOpenEndedMedicationSchedules();
            outcome = "success";
        } catch (RuntimeException ex) {
            log.error("Medication schedule maintenance failed (exception={})", ex.getClass().getSimpleName());
            throw ex;
        } finally {
            sample.stop(meterRegistry.timer(
                    "medicare.scheduler.job.execution",
                    "job", JOB_NAME,
                    "outcome", outcome));
        }
    }
}