package com.carenest.backend.features.medication.job;

import com.carenest.backend.features.medication.entity.MedicationLog;
import com.carenest.backend.features.medication.enums.MedicationLogStatus;
import com.carenest.backend.features.medication.repository.MedicationLogRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MedicationReminderJobTest {

    @Mock
    private MedicationLogRepository medicationLogRepository;

    @Mock
    private MedicationReminderProcessor reminderProcessor;

    @InjectMocks
    private MedicationReminderJob job;

    @Test
    void oneLogFailureDoesNotPoisonTheRemainingBatch() {
        MedicationLog first = log(1L);
        MedicationLog second = log(2L);
        when(medicationLogRepository.findUpcomingUnnotifiedActiveProfileLogs(
                eq(MedicationLogStatus.PENDING), any(Instant.class), any(Instant.class)))
                .thenReturn(List.of(first, second));
        doThrow(new IllegalStateException("first failed"))
                .when(reminderProcessor).process(1L);

        job.scanAndRemindMedications();

        verify(reminderProcessor).process(1L);
        verify(reminderProcessor).process(2L);
    }

    private MedicationLog log(Long id) {
        MedicationLog logItem = new MedicationLog();
        logItem.setId(id);
        return logItem;
    }
}
