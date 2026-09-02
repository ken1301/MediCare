package com.medicare.backend.features.cabinet.job;

import com.medicare.backend.features.cabinet.repository.CabinetMedicineIdempotencyRecordRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CabinetMedicineIdempotencyRetentionJobTest {

    @Mock
    private CabinetMedicineIdempotencyRecordRepository repository;

    @InjectMocks
    private CabinetMedicineIdempotencyRetentionJob retentionJob;

    @Test
    void purgeExpiredDeletesRecordsAtOrBeforeNow() {
        when(repository.deleteExpired(any(Instant.class))).thenReturn(2);

        retentionJob.purgeExpired();

        ArgumentCaptor<Instant> cutoffCaptor = ArgumentCaptor.forClass(Instant.class);
        verify(repository).deleteExpired(cutoffCaptor.capture());
        assertFalse(cutoffCaptor.getValue().isAfter(Instant.now()));
    }
}
