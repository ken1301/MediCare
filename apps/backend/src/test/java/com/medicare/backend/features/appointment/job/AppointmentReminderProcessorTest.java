package com.medicare.backend.features.appointment.job;

import com.medicare.backend.features.appointment.entity.Appointment;
import com.medicare.backend.features.appointment.enums.AppointmentStatus;
import com.medicare.backend.features.appointment.repository.AppointmentRepository;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.family.repository.FamilyMemberRepository;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import com.medicare.backend.features.notification.enums.NotificationType;
import com.medicare.backend.features.notification.service.NotificationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.lang.reflect.Method;
import java.util.Optional;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AppointmentReminderProcessorTest {

    @Mock
    private AppointmentRepository appointmentRepository;

    @Mock
    private NotificationService notificationService;

    @Mock
    private FamilyMemberRepository familyMemberRepository;

    @InjectMocks
    private AppointmentReminderProcessor processor;

    @Test
    void alreadyRemindedAppointmentIsIgnoredBeforeMutation() {
        Appointment appointment = appointment(true, AppointmentStatus.SCHEDULED);
        when(appointmentRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(appointment));

        processor.process(1L);

        verify(appointmentRepository, never()).saveAndFlush(any());
        verifyNoInteractions(notificationService, familyMemberRepository);
    }

    @Test
    void scheduledAppointmentFlushesReminderBeforeCreatingNotification() {
        User user = User.builder().email("owner@example.com").fullName("Owner").build();
        user.setId(9L);
        Appointment appointment = appointment(false, AppointmentStatus.SCHEDULED);
        appointment.getHealthProfile().setUser(user);
        when(appointmentRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(appointment));

        processor.process(1L);

        InOrder order = inOrder(appointmentRepository, notificationService);
        order.verify(appointmentRepository).saveAndFlush(appointment);
        order.verify(notificationService).createNotificationForUser(
                eq(user), anyString(), anyString(), eq(NotificationType.APPOINTMENT),
                eq("APPOINTMENT"), eq(1L));
        verify(appointmentRepository, never()).saveAll(any());
    }

    @Test
    void notificationFailurePropagatesSoAppointmentTransactionCanRollback() {
        User user = User.builder().email("owner@example.com").fullName("Owner").build();
        user.setId(9L);
        Appointment appointment = appointment(false, AppointmentStatus.SCHEDULED);
        appointment.getHealthProfile().setUser(user);
        when(appointmentRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(appointment));
        doThrow(new IllegalStateException("notification failure"))
                .when(notificationService).createNotificationForUser(
                        eq(user), anyString(), anyString(), eq(NotificationType.APPOINTMENT),
                        eq("APPOINTMENT"), eq(1L));

        assertThrows(IllegalStateException.class, () -> processor.process(1L));
        verify(appointmentRepository).saveAndFlush(appointment);
    }

    @Test
    void processorUsesIndependentTransactionPerAppointment() throws NoSuchMethodException {
        Method process = AppointmentReminderProcessor.class.getMethod("process", Long.class);

        assertEquals(Propagation.REQUIRES_NEW,
                process.getAnnotation(Transactional.class).propagation());
    }

    private Appointment appointment(boolean reminderSent, AppointmentStatus status) {
        HealthProfile profile = HealthProfile.builder()
                .fullName("Patient")
                .build();
        Appointment appointment = Appointment.builder()
                .healthProfile(profile)
                .appointmentDate(Instant.now().plusSeconds(3600))
                .status(status)
                .reminderSent(reminderSent)
                .doctorName("Doctor")
                .hospitalName("Hospital")
                .build();
        appointment.setId(1L);
        return appointment;
    }
}
