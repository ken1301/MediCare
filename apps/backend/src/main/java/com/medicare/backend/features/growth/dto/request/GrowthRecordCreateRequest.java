package com.medicare.backend.features.growth.dto.request;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GrowthRecordCreateRequest {

    @NotNull(message = "Vui lòng nhập ngày ghi nhận")
    @PastOrPresent(message = "Ngày ghi nhận không được nằm trong tương lai")
    private LocalDate recordDate;

    @NotNull(message = "Vui lòng nhập cân nặng")
    @DecimalMin(value = "1.0", message = "Cân nặng phải tối thiểu 1.0 kg")
    @DecimalMax(value = "150.0", message = "Cân nặng không được vượt quá 150.0 kg")
    @Digits(integer = 3, fraction = 2, message = "Cân nặng chỉ được tối đa 2 chữ số thập phân")
    private BigDecimal weightKg;

    @NotNull(message = "Vui lòng nhập chiều cao")
    @DecimalMin(value = "30.0", message = "Chiều cao phải tối thiểu 30.0 cm")
    @DecimalMax(value = "250.0", message = "Chiều cao không được vượt quá 250.0 cm")
    @Digits(integer = 3, fraction = 1, message = "Chiều cao chỉ được tối đa 1 chữ số thập phân")
    private BigDecimal heightCm;

    @DecimalMin(value = "20.0", message = "Vòng đầu phải tối thiểu 20.0 cm")
    @DecimalMax(value = "70.0", message = "Vòng đầu không được vượt quá 70.0 cm")
    @Digits(integer = 2, fraction = 1, message = "Vòng đầu chỉ được tối đa 1 chữ số thập phân")
    private BigDecimal headCircumferenceCm;

    @Size(max = 2000, message = "Ghi chú không được vượt quá 2000 ký tự")
    private String notes;
}
