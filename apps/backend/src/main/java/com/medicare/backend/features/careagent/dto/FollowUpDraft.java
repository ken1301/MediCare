package com.medicare.backend.features.careagent.dto;

import java.time.LocalDate;

public record FollowUpDraft(LocalDate prescriptionDate, LocalDate suggestedDate) {}
