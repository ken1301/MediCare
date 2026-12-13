package com.medicare.backend.features.booking.dto.request;

import com.medicare.backend.features.booking.enums.BookingRequestType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Future;
import lombok.Data;

import java.time.Instant;

@Data
public class CreateBookingRequest {

    @Pattern(regexp = "[a-zA-Z0-9_-]{8,80}")
    private String clientRequestId;

    @NotNull(message = "Doctor ID is required")
    @Positive(message = "Doctor ID must be positive")
    private Long doctorId;

    @NotNull(message = "healthProfileId is required")
    @Positive(message = "healthProfileId must be positive")
    private Long healthProfileId;

    @Positive(message = "Family ID must be positive")
    private Long familyId;

    @NotNull(message = "Request type is required")
    private BookingRequestType requestType;

    @NotBlank(message = "Note is required")
    @Size(max = 2000, message = "Patient note must be at most 2000 characters")
    private String note;

    @Size(max = 300, message = "Preferred schedule must be at most 300 characters")
    private String preferredTimeNote;

    @Future(message = "preferredAt must be in the future")
    private Instant preferredAt;
}
