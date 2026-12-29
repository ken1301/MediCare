package com.medicare.backend.features.careagent.dto;

import com.medicare.backend.features.careagent.check.PrescriptionCheckResult;
import com.medicare.backend.features.careagent.draft.ActionDraftStatus;
import com.medicare.backend.features.careagent.draft.ActionDraftType;
import com.medicare.backend.features.medication.dto.request.CreateMedicationRequest;
import java.time.Instant;
import java.util.List;

/** {@code check} is worked out again on every read while a medicine draft is still pending. */
public record ActionDraftResponse(
        Long id,
        ActionDraftType type,
        ActionDraftStatus status,
        Long profileId,
        Instant expiresAt,
        List<CreateMedicationRequest> medications,
        FollowUpDraft followUp,
        PrescriptionCheckResult check,
        List<Long> resultIds) {}
