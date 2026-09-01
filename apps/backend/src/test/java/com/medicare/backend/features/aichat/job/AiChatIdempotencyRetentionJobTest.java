package com.medicare.backend.features.aichat.job;

import com.medicare.backend.features.aichat.repository.AiChatIdempotencyRecordRepository;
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
class AiChatIdempotencyRetentionJobTest {

    @Mock
    private AiChatIdempotencyRecordRepository repository;

    @InjectMocks
    private AiChatIdempotencyRetentionJob retentionJob;

    @Test
    void purgeExpiredRecordsDeletesRecordsAtOrBeforeNow() {
        when(repository.deleteExpiredRecords(any(Instant.class))).thenReturn(2);

        retentionJob.purgeExpiredRecords();

        ArgumentCaptor<Instant> cutoffCaptor = ArgumentCaptor.forClass(Instant.class);
        verify(repository).deleteExpiredRecords(cutoffCaptor.capture());
        assertFalse(cutoffCaptor.getValue().isAfter(Instant.now()));
    }
}