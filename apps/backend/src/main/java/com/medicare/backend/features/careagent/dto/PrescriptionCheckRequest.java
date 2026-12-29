package com.medicare.backend.features.careagent.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;

public record PrescriptionCheckRequest(
        @NotEmpty @Size(max = 30) List<@NotBlank @Size(max = 200) String> medicineNames) {}
