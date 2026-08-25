package com.medicare.backend.features.medication.dto.request;

import com.medicare.backend.features.medication.enums.MedicationLogStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class CheckInMedicationRequest {

    @NotNull(message = "Trạng thái không được để trống")
    private MedicationLogStatus status;

    @Size(max = 2000, message = "Notes must not exceed 2000 characters")
    private String notes;
}
