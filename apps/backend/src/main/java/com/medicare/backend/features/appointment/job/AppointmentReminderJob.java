package com.medicare.backend.features.appointment.job;

import com.medicare.backend.features.appointment.entity.Appointment;
import com.medicare.backend.features.appointment.enums.AppointmentStatus;
import com.medicare.backend.features.appointment.repository.AppointmentRepository;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class AppointmentReminderJob {

    private final AppointmentRepository appointmentRepository;
    private final AppointmentReminderProcessor reminderProcessor;
    private final MeterRegistry meterRegistry;

    @Scheduled(cron = "0 0 * * * *")
    public void sendAppointmentReminders() {
        Timer.Sample sample = Timer.start(meterRegistry);
        String outcome = "failure";
        try {
            log.info("Starting Appointment Reminder Job...");

            Instant now = Instant.now();
            Instant in24Hours = now.plus(24, ChronoUnit.HOURS);
            List<Appointment> upcomingAppointments = appointmentRepository
                    .findUpcomingUnremindedActiveProfileAppointments(
                            AppointmentStatus.SCHEDULED, now, in24Hours);

            meterRegistry.summary("medicare.scheduler.batch.size", "job", "appointment_reminder")
                    .record(upcomingAppointments.size());

            for (Appointment appointment : upcomingAppointments) {
                try {
                    reminderProcessor.process(appointment.getId());
                    meterRegistry.counter(
                                    "medicare.scheduler.items",
                                    "job", "appointment_reminder",
                                    "outcome", "completed")
                            .increment();
                } catch (RuntimeException ex) {
                    meterRegistry.counter(
                                    "medicare.scheduler.items",
                                    "job", "appointment_reminder",
                                    "outcome", "failed")
                            .increment();
                    log.warn("Could not send appointment reminder; item skipped (exception={})", ex.getClass().getSimpleName());
                }
            }

            if (upcomingAppointments.isEmpty()) {
                log.info("No upcoming appointments require reminders at this time.");
            } else {
                log.info("Processed reminders for {} appointments.", upcomingAppointments.size());
            }
            outcome = "success";
        } finally {
            sample.stop(meterRegistry.timer(
                    "medicare.scheduler.job.execution",
                    "job", "appointment_reminder",
                    "outcome", outcome));
        }
    }
}
