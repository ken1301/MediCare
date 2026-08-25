package com.medicare.backend.features.vaccination.dto.request;

import jakarta.validation.constraints.Min;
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
import io.swagger.v3.oas.annotations.media.Schema;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateVaccinationRequest {

    @NotBlank(message = "Tên vắc xin không được để trống")
    @Size(max = 200, message = "Tên vắc xin không được vượt quá 200 ký tự")
    @Schema(description = "Tên vắc xin", example = "Vắc-xin 6 trong 1 Hexaxim")
    private String vaccineName;

    @NotNull(message = "Số thứ tự mũi tiêm không được để trống")
    @Positive(message = "Số thứ tự mũi tiêm phải lớn hơn 0")
    @Schema(description = "Mũi thứ mấy (ví dụ: 1, 2, 99 cho mũi nhắc lại)", example = "1")
    private Integer doseNumber;

    @NotBlank(message = "Trạng thái không được để trống")
    @Pattern(regexp = "(?i)^(PENDING|COMPLETED|MISSED)$", message = "Trạng thái không hợp lệ")
    @Schema(description = "Trạng thái mũi tiêm (COMPLETED hoặc PENDING)", example = "COMPLETED")
    private String status;

    @NotNull(message = "Ngày tiêm/dự kiến không được để trống")
    @Schema(description = "Ngày tiêm thực tế hoặc ngày hẹn dự kiến", example = "2026-05-18")
    private LocalDate date;

    @Size(max = 200, message = "Địa điểm tiêm không được vượt quá 200 ký tự")
    @Schema(description = "Địa điểm tiêm", example = "VNVC Hoàng Văn Thụ")
    private String location;

    @Min(value = 1, message = "Khoảng cách giữa các mũi tiêm phải lớn hơn hoặc bằng 1 ngày")
    @Schema(description = "Khoảng cách giữa các mũi tiêm (ngày)", example = "30")
    private Integer doseIntervalDays;

    @Size(max = 2000, message = "Ghi chú không được vượt quá 2000 ký tự")
    @Schema(description = "Ghi chú", example = "Sau khi tiêm nhớ theo dõi nhiệt độ")
    private String notes;
}
