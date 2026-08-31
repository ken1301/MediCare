package com.medicare.backend.features.healthprofile.dto.request;

import com.medicare.backend.features.auth.enums.Gender;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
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
public class HealthProfileUpdateRequest {

    @NotBlank(message = "Vui lòng nhập họ và tên")
    @Size(max = 100, message = "Họ và tên không được vượt quá 100 ký tự")
    private String fullName;

    @NotNull(message = "Vui lòng nhập ngày sinh")
    @PastOrPresent(message = "Ngày sinh không được nằm trong tương lai")
    private LocalDate dateOfBirth;

    @NotNull(message = "Vui lòng chọn giới tính")
    private Gender gender;

    @Size(max = 50, message = "Quan hệ không được vượt quá 50 ký tự")
    private String relationship;

    @Size(max = 2000, message = "Ghi chú không được vượt quá 2000 ký tự")
    private String notes;

    @Size(max = 500, message = "Đường dẫn ảnh đại diện không được vượt quá 500 ký tự")
    private String avatarUrl;

    private Boolean isChild;

    @DecimalMin(value = "30.0", message = "Chiều cao phải tối thiểu 30.0 cm")
    @DecimalMax(value = "250.0", message = "Chiều cao không được vượt quá 250.0 cm")
    @Digits(integer = 3, fraction = 1, message = "Chiều cao chỉ được tối đa 1 chữ số thập phân")
    private BigDecimal height;

    @DecimalMin(value = "1.0", message = "Cân nặng phải tối thiểu 1.0 kg")
    @DecimalMax(value = "150.0", message = "Cân nặng không được vượt quá 150.0 kg")
    @Digits(integer = 3, fraction = 2, message = "Cân nặng chỉ được tối đa 2 chữ số thập phân")
    private BigDecimal weight;
}
