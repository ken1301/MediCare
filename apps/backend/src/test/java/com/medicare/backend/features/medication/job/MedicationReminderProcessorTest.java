package com.medicare.backend.features.medication.job;

import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.family.repository.FamilyMemberRepository;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import com.medicare.backend.features.medication.entity.Medication;
import com.medicare.backend.features.medication.entity.MedicationLog;
import com.medicare.backend.features.medication.enums.MedicationFrequency;
import com.medicare.backend.features.medication.enums.MedicationLogStatus;
import com.medicare.backend.features.medication.repository.MedicationLogRepository;
import com.medicare.backend.features.notification.service.NotificationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Method;
import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MedicationReminderProcessorTest {

    @Mock
    private MedicationLogRepository medicationLogRepository;

    @Mock
    private FamilyMemberRepository familyMemberRepository;

    @Mock
    private NotificationService notificationService;

    @InjectMocks
    private MedicationReminderProcessor processor;

    @Test
    void alreadyNotifiedLogIsIgnored() {
        MedicationLog logItem = log(true, MedicationLogStatus.PENDING);
        when(medicationLogRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(logItem));

        processor.process(1L);

        verify(medicationLogRepository, never()).saveAndFlush(any());
        verifyNoInteractions(notificationService, familyMemberRepository);
    }

    @Test
    void pendingLogFlushesBeforeIdempotentNotification() {
        User user = User.builder().email("owner@example.com").fullName("Owner").build();
        user.setId(9L);
        MedicationLog logItem = log(false, MedicationLogStatus.PENDING);
        logItem.getMedication().getHealthProfile().setUser(user);
        when(medicationLogRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(logItem));

        processor.process(1L);

        InOrder order = inOrder(medicationLogRepository, notificationService);
        order.verify(medicationLogRepository).saveAndFlush(logItem);
        order.verify(notificationService).createMedicationReminderIfAbsent(
                anyList(), anyString(), anyString(), eq(1L));
    }

    @Test
    void notificationFailurePropagatesForPerLogRollback() {
        MedicationLog logItem = log(false, MedicationLogStatus.PENDING);
        when(medicationLogRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(logItem));
        doThrow(new IllegalStateException("notification failure"))
                .when(notificationService).createMedicationReminderIfAbsent(
                        anyList(), anyString(), anyString(), eq(1L));

        assertThrows(IllegalStateException.class, () -> processor.process(1L));
        verify(medicationLogRepository).saveAndFlush(logItem);
    }

    @Test
    void processorUsesIndependentTransactionPerLog() throws NoSuchMethodException {
        Method process = MedicationReminderProcessor.class.getMethod("process", Long.class);

        assertEquals(Propagation.REQUIRES_NEW,
                process.getAnnotation(Transactional.class).propagation());
    }

    private MedicationLog log(boolean notified, MedicationLogStatus status) {
        HealthProfile profile = HealthProfile.builder().fullName("Patient").build();
        Medication medication = Medication.builder()
                .healthProfile(profile)
                .medicineName("Medicine")
                .dosage("1 viên")
                .frequency(MedicationFrequency.DAILY)
                .startDate(java.time.LocalDate.now())
                .build();
        MedicationLog logItem = MedicationLog.builder()
                .medication(medication)
                .scheduledTime(Instant.now().plusSeconds(300))
                .status(status)
                .isNotified(notified)
                .build();
        logItem.setId(1L);
        return logItem;
    }
}
