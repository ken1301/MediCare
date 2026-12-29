package com.medicare.backend.features.careagent.draft;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.medicare.backend.features.careagent.dto.FollowUpDraft;
import com.medicare.backend.features.medication.dto.request.CreateMedicationRequest;
import java.util.List;

/** What the user reviewed; both parts are absent once the retention job has emptied the draft. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ActionDraftPayload(List<CreateMedicationRequest> medications, FollowUpDraft followUp) {}
