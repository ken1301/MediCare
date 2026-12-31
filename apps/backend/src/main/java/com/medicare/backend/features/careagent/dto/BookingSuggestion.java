package com.medicare.backend.features.careagent.dto;

import com.medicare.backend.features.booking.enums.BookingRequestType;
import java.time.LocalDate;

/** What the agent prepared for the booking card; {@code date} and {@code shift} are absent for an online chat. */
public record BookingSuggestion(
        Long doctorId, BookingRequestType requestType, LocalDate date, String shift) {}
