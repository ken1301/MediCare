package com.medicare.backend.features.careagent.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.LocalDate;

/** {@code suggestion} is only there when the agent prepared the booking. */
public record FollowUpDraft(
        LocalDate prescriptionDate,
        LocalDate suggestedDate,
        @JsonInclude(JsonInclude.Include.NON_NULL) BookingSuggestion suggestion) {

    public FollowUpDraft(LocalDate prescriptionDate, LocalDate suggestedDate) {
        this(prescriptionDate, suggestedDate, null);
    }
}
