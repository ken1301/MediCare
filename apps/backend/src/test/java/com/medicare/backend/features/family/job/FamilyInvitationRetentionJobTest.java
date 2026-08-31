package com.medicare.backend.features.family.job;

import com.medicare.backend.features.family.enums.InvitationStatus;
import com.medicare.backend.features.family.repository.FamilyInvitationRepository;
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
class FamilyInvitationRetentionJobTest {

    @Mock
    private FamilyInvitationRepository familyInvitationRepository;

    @InjectMocks
    private FamilyInvitationRetentionJob retentionJob;

    @Test
    void expireAndPurgeInvitations_marksPendingAndPurgesOnlyOldExpiredRows() {
        when(familyInvitationRepository.markPendingInvitationsExpired(
                any(Instant.class), any(InvitationStatus.class), any(InvitationStatus.class)))
                .thenReturn(3);
        when(familyInvitationRepository.purgeExpiredInvitations(
                any(Instant.class), any(InvitationStatus.class)))
                .thenReturn(2);

        retentionJob.expireAndPurgeInvitations();

        ArgumentCaptor<Instant> nowCaptor = ArgumentCaptor.forClass(Instant.class);
        verify(familyInvitationRepository).markPendingInvitationsExpired(
                nowCaptor.capture(),
                org.mockito.Mockito.eq(InvitationStatus.PENDING),
                org.mockito.Mockito.eq(InvitationStatus.EXPIRED));
        ArgumentCaptor<Instant> purgeBeforeCaptor = ArgumentCaptor.forClass(Instant.class);
        verify(familyInvitationRepository).purgeExpiredInvitations(
                purgeBeforeCaptor.capture(),
                org.mockito.Mockito.eq(InvitationStatus.EXPIRED));

        assertFalse(purgeBeforeCaptor.getValue().isAfter(nowCaptor.getValue().minusSeconds(24 * 60 * 60)));
    }
}