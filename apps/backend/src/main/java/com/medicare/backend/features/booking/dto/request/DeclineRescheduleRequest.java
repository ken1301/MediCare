package com.medicare.backend.features.booking.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class DeclineRescheduleRequest {

    @NotBlank(message = "reason is required")
    @Size(max = 2000, message = "reason must be at most 2000 characters")
    private String reason;
}
