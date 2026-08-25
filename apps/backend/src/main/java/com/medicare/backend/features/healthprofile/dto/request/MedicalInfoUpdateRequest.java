package com.medicare.backend.features.healthprofile.dto.request;

import com.medicare.backend.features.healthprofile.enums.BloodType;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MedicalInfoUpdateRequest {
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
