package com.medicare.backend.features.appointment.job;

import com.medicare.backend.features.appointment.entity.Appointment;
import com.medicare.backend.features.appointment.enums.AppointmentStatus;
import com.medicare.backend.features.appointment.repository.AppointmentRepository;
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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AppointmentReminderJobTest {

    @Mock
    private AppointmentRepository appointmentRepository;

    @Mock
    private AppointmentReminderProcessor reminderProcessor;

    private SimpleMeterRegistry meterRegistry;
    private AppointmentReminderJob job;

    @BeforeEach
    void setUp() {
        meterRegistry = new SimpleMeterRegistry();
        job = new AppointmentReminderJob(appointmentRepository, reminderProcessor, meterRegistry);
    }

    @Test
    void oneAppointmentFailureDoesNotPoisonTheRemainingBatch() {
        Appointment first = appointment(1L);
        Appointment second = appointment(2L);
        when(appointmentRepository.findUpcomingUnremindedActiveProfileAppointments(
                eq(AppointmentStatus.SCHEDULED), any(Instant.class), any(Instant.class)))
                .thenReturn(List.of(first, second));
        doThrow(new IllegalStateException("first failed"))
                .when(reminderProcessor).process(1L);

        job.sendAppointmentReminders();

        verify(reminderProcessor).process(1L);
        verify(reminderProcessor).process(2L);

        assertEquals(1, meterRegistry.get("medicare.scheduler.job.execution")
                .tag("job", "appointment_reminder")
                .tag("outcome", "success")
                .timer().count());
        assertEquals(1, meterRegistry.get("medicare.scheduler.batch.size")
                .tag("job", "appointment_reminder")
                .summary().count());
        assertEquals(2.0, meterRegistry.get("medicare.scheduler.batch.size")
                .tag("job", "appointment_reminder")
                .summary().totalAmount());
        assertEquals(1.0, meterRegistry.get("medicare.scheduler.items")
                .tag("job", "appointment_reminder")
                .tag("outcome", "completed")
                .counter().count());
        assertEquals(1.0, meterRegistry.get("medicare.scheduler.items")
                .tag("job", "appointment_reminder")
                .tag("outcome", "failed")
                .counter().count());
    }

    @Test
    void repositoryQueryFailurePropagatesAndRecordsTimerFailure() {
        RuntimeException failure = new RuntimeException("Database error");
        when(appointmentRepository.findUpcomingUnremindedActiveProfileAppointments(
                eq(AppointmentStatus.SCHEDULED), any(Instant.class), any(Instant.class)))
                .thenThrow(failure);

        assertEquals(failure, assertThrows(RuntimeException.class, job::sendAppointmentReminders));

        assertEquals(1, meterRegistry.get("medicare.scheduler.job.execution")
                .tag("job", "appointment_reminder")
                .tag("outcome", "failure")
                .timer().count());
        assertNull(meterRegistry.find("medicare.scheduler.batch.size").summary());
        assertNull(meterRegistry.find("medicare.scheduler.items").counter());
    }

    private Appointment appointment(Long id) {
        Appointment appointment = Appointment.builder()
                .status(AppointmentStatus.SCHEDULED)
                .reminderSent(false)
                .appointmentDate(Instant.now().plusSeconds(3600))
                .build();
        appointment.setId(id);
        return appointment;
    }
}
