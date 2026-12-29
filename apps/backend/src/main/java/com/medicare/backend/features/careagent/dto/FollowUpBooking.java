package com.medicare.backend.features.careagent.dto;

import com.medicare.backend.features.booking.enums.BookingRequestType;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;

/** What the user chose on the follow-up card; booking rules are applied when it is sent. */
public record FollowUpBooking(
        @NotNull Long doctorId,
        @NotNull BookingRequestType requestType,
        Instant preferredAt,
        @Size(max = 300) String preferredTimeNote,
        @Size(max = 2000) String message,
        boolean shareMedicines) {}
