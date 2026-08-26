package com.medicare.backend.features.medication.dto.request;

import com.medicare.backend.features.medication.enums.MedicationFrequency;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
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
public class CreateMedicationRequest {

    @NotBlank(message = "Tên thuốc không được để trống")
    @Size(max = 200, message = "Medicine name must not exceed 200 characters")
    private String medicineName;

    @Size(max = 100, message = "Dosage must not exceed 100 characters")
    private String dosage;

    @jakarta.validation.constraints.DecimalMin(value = "0.001", message = "Liều lượng phải lớn hơn hoặc bằng 0.001")
    @jakarta.validation.constraints.Digits(integer = 9, fraction = 3, message = "Liều lượng chỉ hỗ trợ tối đa 9 chữ số nguyên và 3 chữ số thập phân")
    private java.math.BigDecimal doseQuantity;

    private com.medicare.backend.features.medication.enums.MedicineUnit doseUnit;

    @NotNull(message = "Tần suất uống thuốc không được để trống")
    private MedicationFrequency frequency;

    @Positive(message = "Số lần uống trong ngày phải lớn hơn 0")
    @Max(value = 24, message = "Số lần uống trong ngày không được vượt quá 24")
    private Integer timesPerDay;

    // Danh sách giờ uống thuốc, VD: ["08:00", "13:00", "20:00"]
    @Size(max = 24, message = "Số lượng khung giờ không được vượt quá 24")
    private List<@Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$", message = "Định dạng giờ không hợp lệ. Vui lòng dùng HH:mm (VD: 08:00)") String> timeSlots;

    @NotNull(message = "Ngày bắt đầu không được để trống")
    private LocalDate startDate;

    private LocalDate endDate;

    @Size(max = 2000, message = "Notes must not exceed 2000 characters")
    private String notes;
}
