package com.carenest.backend.features.appointment.job;

import com.carenest.backend.features.appointment.entity.Appointment;
import com.carenest.backend.features.appointment.enums.AppointmentStatus;
import com.carenest.backend.features.appointment.repository.AppointmentRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AppointmentReminderJobTest {

    @Mock
    private AppointmentRepository appointmentRepository;

    @Mock
    private AppointmentReminderProcessor reminderProcessor;

    @InjectMocks
    private AppointmentReminderJob job;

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
