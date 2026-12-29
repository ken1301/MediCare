package com.medicare.backend.features.careagent.dto;

import com.medicare.backend.features.careagent.draft.ActionDraftType;
import com.medicare.backend.features.medication.dto.request.CreateMedicationRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/** {@code medications} belongs to MEDICATION_BATCH, {@code followUp} to FOLLOW_UP_BOOKING. */
public record CreateActionDraftRequest(
        @NotNull ActionDraftType type,
        Long replacesDraftId,
        @Size(max = 30) List<@NotNull @Valid CreateMedicationRequest> medications,
        FollowUpDraft followUp) {}
