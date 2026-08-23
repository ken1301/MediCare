package com.medicare.backend.features.auth.job;

import com.medicare.backend.features.auth.repository.UserRepository;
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
class AuthRetentionJobTest {

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private AuthRetentionJob authRetentionJob;

    @Test
    void purgeExpiredResetTokens_verifiesCutoffAtOrBeforeNow() {
        Instant beforeCall = Instant.now();
        when(userRepository.clearExpiredResetPasswordTokens(any(Instant.class))).thenReturn(5);

        authRetentionJob.purgeExpiredResetTokens();

        ArgumentCaptor<Instant> cutoffCaptor = ArgumentCaptor.forClass(Instant.class);
        verify(userRepository).clearExpiredResetPasswordTokens(cutoffCaptor.capture());

        Instant cutoff = cutoffCaptor.getValue();
        Instant afterCall = Instant.now();

        assertFalse(cutoff.isBefore(beforeCall), "Cutoff should be at or after start of job execution");
        assertFalse(cutoff.isAfter(afterCall), "Cutoff should be at or before now");
    }
}
