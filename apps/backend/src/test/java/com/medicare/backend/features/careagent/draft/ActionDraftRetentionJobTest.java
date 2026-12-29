package com.medicare.backend.features.careagent.draft;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.medicare.backend.features.careagent.CareAgentIntegrationTestBase;
import com.medicare.backend.features.careagent.check.PrescriptionCheckResult;
import com.medicare.backend.features.healthprofile.enums.DrugAllergyStatus;
import com.medicare.backend.features.medication.dto.request.CreateMedicationRequest;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class ActionDraftRetentionJobTest extends CareAgentIntegrationTestBase {

    @Autowired
    private ActionDraftRetentionJob job;
    @Autowired
    private ActionDraftRepository repository;

    @Test
    void expiresOverdueDraftsAndEmptiesOldOnes() {
        Long open = draft(ActionDraftStatus.PENDING, Duration.ofHours(1));
        Long overdue = draft(ActionDraftStatus.PENDING, Duration.ofMinutes(-1));
        Long recent = draft(ActionDraftStatus.CONFIRMED, Duration.ofDays(-6));
        Long old = draft(ActionDraftStatus.CONFIRMED, Duration.ofDays(-8));
        Long oldPending = draft(ActionDraftStatus.PENDING, Duration.ofDays(-8));

        job.run();
        job.run();

        assertEquals(ActionDraftStatus.PENDING, read(open).getStatus());
        assertEquals(ActionDraftStatus.EXPIRED, read(overdue).getStatus());
        assertNotNull(read(overdue).getPayload().medications());
        assertNotNull(read(recent).getConfirmedCheck());

        ActionDraft purged = read(old);
        assertEquals(new ActionDraftPayload(null, null), purged.getPayload());
        assertNull(purged.getConfirmedCheck());
        assertEquals(List.of(5L, 6L), purged.getResultIds());
        assertEquals(ActionDraftStatus.CONFIRMED, purged.getStatus());
        assertEquals(1L, purged.getVersion());
        assertEquals(ActionDraftStatus.EXPIRED, read(oldPending).getStatus());
        assertNull(read(oldPending).getPayload().medications());
    }

    private ActionDraft read(Long id) {
        return repository.findById(id).orElseThrow();
    }

    private Long draft(ActionDraftStatus status, Duration untilExpiry) {
        return repository.saveAndFlush(ActionDraft.builder()
                .creatorUserId(owner.getId())
                .healthProfileId(profile.getId())
                .type(ActionDraftType.MEDICATION_BATCH)
                .status(status)
                .payload(new ActionDraftPayload(
                        List.of(CreateMedicationRequest.builder().medicineName("Hapacol").build()), null))
                .confirmedCheck(new PrescriptionCheckResult(
                        List.of(), DrugAllergyStatus.NONE, null, List.of(), "hash"))
                .resultIds(List.of(5L, 6L))
                .expiresAt(Instant.now().plus(untilExpiry))
                .build()).getId();
    }
}
