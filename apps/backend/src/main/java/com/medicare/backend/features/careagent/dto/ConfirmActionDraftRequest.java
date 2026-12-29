package com.medicare.backend.features.careagent.dto;

import jakarta.validation.Valid;
import java.util.List;

/** The first two belong to MEDICATION_BATCH, {@code booking} to FOLLOW_UP_BOOKING. */
public record ConfirmActionDraftRequest(
        String acceptedCheckHash, List<Integer> acknowledgedAllergyItems, @Valid FollowUpBooking booking) {}
