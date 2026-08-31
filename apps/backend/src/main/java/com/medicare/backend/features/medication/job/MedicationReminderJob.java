package com.medicare.backend.features.medication.job;

import com.medicare.backend.features.medication.entity.MedicationLog;
import com.medicare.backend.features.medication.enums.MedicationLogStatus;
import com.medicare.backend.features.medication.repository.MedicationLogRepository;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class MedicationReminderJob {

    private final MedicationLogRepository medicationLogRepository;
    private final MedicationReminderProcessor reminderProcessor;
    private final MeterRegistry meterRegistry;

    @Scheduled(cron = "0 0/5 * * * *")
    public void scanAndRemindMedications() {
        Timer.Sample sample = Timer.start(meterRegistry);
        String outcome = "failure";
        try {
            log.info("Bắt đầu Cronjob: Quét lịch uống thuốc sắp tới...");
            Instant now = Instant.now();
            Instant startWindow = now.minus(15, ChronoUnit.MINUTES);
            Instant endWindow = now.plus(15, ChronoUnit.MINUTES);
            List<MedicationLog> upcomingLogs = medicationLogRepository
                    .findUpcomingUnnotifiedActiveProfileLogs(
                            MedicationLogStatus.PENDING, startWindow, endWindow);

            meterRegistry.summary("medicare.scheduler.batch.size", "job", "medication_reminder")
                    .record(upcomingLogs.size());

            for (MedicationLog logItem : upcomingLogs) {
                try {
                    reminderProcessor.process(logItem.getId());
                    meterRegistry.counter(
                                    "medicare.scheduler.items",
                                    "job", "medication_reminder",
                                    "outcome", "completed")
                            .increment();
                } catch (RuntimeException ex) {
                    meterRegistry.counter(
                                    "medicare.scheduler.items",
                                    "job", "medication_reminder",
                                    "outcome", "failed")
                            .increment();
                    log.warn("Không thể gửi nhắc thuốc; item skipped (exception={})", ex.getClass().getSimpleName());
                }
            }

            if (upcomingLogs.isEmpty()) {
                log.info("Cronjob hoàn tất: Không có lịch uống thuốc mới nào.");
            } else {
                log.info("Cronjob đã xử lý {} cữ thuốc.", upcomingLogs.size());
            }
            outcome = "success";
        } finally {
            sample.stop(meterRegistry.timer(
                    "medicare.scheduler.job.execution",
                    "job", "medication_reminder",
                    "outcome", outcome));
        }
    }
}
