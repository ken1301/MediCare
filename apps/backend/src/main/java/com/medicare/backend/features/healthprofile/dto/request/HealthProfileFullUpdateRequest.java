package com.medicare.backend.features.healthprofile.dto.request;

import com.medicare.backend.features.auth.enums.Gender;
import com.medicare.backend.features.healthprofile.enums.BloodType;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Pattern;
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
public class HealthProfileFullUpdateRequest {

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

    @DecimalMin(value = "30.0", message = "Chiều cao phải tối thiểu 30.0 cm")
    @DecimalMax(value = "250.0", message = "Chiều cao không được vượt quá 250.0 cm")
    @Digits(integer = 3, fraction = 1, message = "Chiều cao chỉ được tối đa 1 chữ số thập phân")
    private BigDecimal height;

    @DecimalMin(value = "1.0", message = "Cân nặng phải tối thiểu 1.0 kg")
    @DecimalMax(value = "150.0", message = "Cân nặng không được vượt quá 150.0 kg")
    @Digits(integer = 3, fraction = 2, message = "Cân nặng chỉ được tối đa 2 chữ số thập phân")
    private BigDecimal weight;

    private BloodType bloodType;

    @Size(max = 2000, message = "Tiền sử dị ứng không được vượt quá 2000 ký tự")
    private String allergies;

    @Size(max = 2000, message = "Bệnh mãn tính không được vượt quá 2000 ký tự")
    private String chronicDiseases;

    @Size(max = 100, message = "Tên người liên hệ khẩn cấp không được vượt quá 100 ký tự")
    private String emergencyContactName;

    @Size(max = 20, message = "Số điện thoại liên hệ khẩn cấp không được vượt quá 20 ký tự")
    @Pattern(regexp = "^$|^(?=.*[0-9])\\+?[0-9\\s\\-\\(\\)]{7,20}$", message = "Số điện thoại liên hệ khẩn cấp không đúng định dạng")
    private String emergencyContactPhone;
}