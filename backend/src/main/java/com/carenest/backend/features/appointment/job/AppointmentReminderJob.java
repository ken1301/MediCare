package com.carenest.backend.features.appointment.job;

import com.carenest.backend.features.appointment.entity.Appointment;
import com.carenest.backend.features.appointment.enums.AppointmentStatus;
import com.carenest.backend.features.appointment.repository.AppointmentRepository;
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

    @Scheduled(cron = "0 0 * * * *")
    public void sendAppointmentReminders() {
        log.info("Starting Appointment Reminder Job...");

        Instant now = Instant.now();
        Instant in24Hours = now.plus(24, ChronoUnit.HOURS);
        List<Appointment> upcomingAppointments = appointmentRepository
                .findUpcomingUnremindedActiveProfileAppointments(
                        AppointmentStatus.SCHEDULED, now, in24Hours);

        for (Appointment appointment : upcomingAppointments) {
            try {
                reminderProcessor.process(appointment.getId());
            } catch (RuntimeException ex) {
                log.warn("Could not send reminder for appointment ID {}", appointment.getId(), ex);
            }
        }

        if (upcomingAppointments.isEmpty()) {
            log.info("No upcoming appointments require reminders at this time.");
        } else {
            log.info("Processed reminders for {} appointments.", upcomingAppointments.size());
        }
    }
}
