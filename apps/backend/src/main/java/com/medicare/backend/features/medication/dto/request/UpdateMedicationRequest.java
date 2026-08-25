package com.medicare.backend.features.medication.dto.request;

import com.medicare.backend.features.medication.enums.MedicationFrequency;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.List;
import jakarta.validation.constraints.Size;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class UpdateMedicationRequest {
    @Size(max = 200, message = "Medicine name must not exceed 200 characters")
    private String medicineName;
    @Size(max = 100, message = "Dosage must not exceed 100 characters")
    private String dosage;
    @jakarta.validation.constraints.DecimalMin(value = "0.001", message = "Liều lượng phải lớn hơn hoặc bằng 0.001")
    @jakarta.validation.constraints.Digits(integer = 9, fraction = 3, message = "Liều lượng chỉ hỗ trợ tối đa 9 chữ số nguyên và 3 chữ số thập phân")
    private java.math.BigDecimal doseQuantity;
    private com.medicare.backend.features.medication.enums.MedicineUnit doseUnit;
    private MedicationFrequency frequency;
    private Integer timesPerDay;
    private List<String> timeSlots;
    private LocalDate startDate;
    private LocalDate endDate;
    @Size(max = 2000, message = "Notes must not exceed 2000 characters")
    private String notes;
}
