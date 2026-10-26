package com.medicare.backend.features.doctorverification.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDate;

@Data
public class ApproveDoctorVerificationRequest {

    @NotBlank(message = "Vui lòng nhập phạm vi đã xác minh")
    @Size(max = 4000, message = "Phạm vi đã xác minh không được vượt quá 4000 ký tự")
    private String verifiedScope;

    @NotBlank(message = "Vui lòng nhập ghi chú đánh giá")
    @Size(max = 4000, message = "Ghi chú đánh giá không được vượt quá 4000 ký tự")
    private String reviewNotes;

    private LocalDate credentialValidUntil;

    private Boolean credentialNoExpiryConfirmed;

    @Size(max = 1000, message = "Lý do không có ngày hết hạn không được vượt quá 1000 ký tự")
    private String credentialNoExpiryReason;
}
