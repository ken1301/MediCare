package com.carenest.backend.features.medication.job;

import com.carenest.backend.features.medication.entity.MedicationLog;
import com.carenest.backend.features.medication.enums.MedicationLogStatus;
import com.carenest.backend.features.medication.repository.MedicationLogRepository;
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

    @Scheduled(cron = "0 0/5 * * * *")
    public void scanAndRemindMedications() {
        log.info("Bắt đầu Cronjob: Quét lịch uống thuốc sắp tới...");
        Instant now = Instant.now();
        Instant next15Mins = now.plus(15, ChronoUnit.MINUTES);
        List<MedicationLog> upcomingLogs = medicationLogRepository
                .findUpcomingUnnotifiedActiveProfileLogs(
                        MedicationLogStatus.PENDING, now, next15Mins);

        for (MedicationLog logItem : upcomingLogs) {
            try {
                reminderProcessor.process(logItem.getId());
            } catch (RuntimeException ex) {
                log.warn("Không thể gửi nhắc thuốc cho log ID {}", logItem.getId(), ex);
            }
        }

        if (upcomingLogs.isEmpty()) {
            log.info("Cronjob hoàn tất: Không có lịch uống thuốc mới nào.");
        } else {
            log.info("Cronjob đã xử lý {} cữ thuốc.", upcomingLogs.size());
        }
    }
}
