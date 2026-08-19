package com.carenest.backend.features.medication.dto.request;

import com.carenest.backend.features.medication.enums.MedicationFrequency;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.List;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class UpdateMedicationRequest {
    private String medicineName;
    private String dosage;
    @jakarta.validation.constraints.DecimalMin(value = "0.001", message = "Liều lượng phải lớn hơn hoặc bằng 0.001")
    @jakarta.validation.constraints.Digits(integer = 9, fraction = 3, message = "Liều lượng chỉ hỗ trợ tối đa 9 chữ số nguyên và 3 chữ số thập phân")
    private java.math.BigDecimal doseQuantity;
    private com.carenest.backend.features.medication.enums.MedicineUnit doseUnit;
    private MedicationFrequency frequency;
    private Integer timesPerDay;
    private List<String> timeSlots;
    private LocalDate startDate;
    private LocalDate endDate;
    private String notes;
}
