package com.medicare.backend.features.notification.controller;

import com.medicare.backend.features.appointment.entity.Appointment;
import com.medicare.backend.features.appointment.repository.AppointmentRepository;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.family.util.FamilySecurityUtil;
import com.medicare.backend.features.growth.repository.GrowthRecordRepository;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import com.medicare.backend.features.medication.repository.MedicationLogRepository;
import com.medicare.backend.features.notification.entity.Notification;
import com.medicare.backend.features.notification.repository.NotificationRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class NotificationCareControllerTest {
    private final NotificationRepository inbox = mock(NotificationRepository.class);
    private final AppointmentRepository appointments = mock(AppointmentRepository.class);
    private final FamilySecurityUtil security = mock(FamilySecurityUtil.class);
    private final NotificationCareController controller = new NotificationCareController(inbox,
            mock(MedicationLogRepository.class), appointments, mock(GrowthRecordRepository.class), security);
    private final User owner = User.builder().build();

    NotificationCareControllerTest() {
        owner.setId(1L);
        when(inbox.findById(3L)).thenReturn(Optional.of(Notification.builder()
                .user(owner).referenceType("APPOINTMENT").referenceId(12L).build()));
    }

    @Test
    void checksRecipientBeforeReadingAnyAppointment() {
        User other = User.builder().build();
        other.setId(2L);
        assertThrows(AccessDeniedException.class, () -> controller.resolve(3L, other));
        verifyNoInteractions(appointments, security);
    }

    @Test
    void checksCurrentProfileAccessEvenForAnOldNotification() {
        HealthProfile profile = HealthProfile.builder().build();
        profile.setId(27L);
        when(appointments.findById(12L)).thenReturn(Optional.of(
                Appointment.builder().healthProfile(profile).build()));
        when(security.checkCanReadHealthProfile(27L)).thenReturn(profile)
                .thenThrow(new AccessDeniedException("revoked"));
        var resolved = controller.resolve(3L, owner).getData();
        assertEquals(27L, resolved.profileId());
        assertEquals(12L, resolved.referenceId());
        assertThrows(AccessDeniedException.class, () -> controller.resolve(3L, owner));
    }

    @Test
    void deletedTargetDoesNotOpenAnotherProfile() {
        when(appointments.findById(12L)).thenReturn(Optional.empty());
        assertThrows(AccessDeniedException.class, () -> controller.resolve(3L, owner));
        verifyNoInteractions(security);
    }
}
