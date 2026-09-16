package com.medicare.backend.features.vaccination.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateScheduledDoseRequest {

    @NotNull(message = "Ngày dự kiến không được để trống")
    @FutureOrPresent(message = "Ngày dự kiến không được ở quá khứ")
    @Schema(description = "Ngày dự kiến của mũi tiêm", example = "2026-05-18")
    private LocalDate scheduledDate;

    @Size(max = 200, message = "Địa điểm tiêm không được vượt quá 200 ký tự")
    @Schema(description = "Địa điểm tiêm", example = "VNVC Hoàng Văn Thụ")
    private String location;

    @Size(max = 2000, message = "Ghi chú không được vượt quá 2000 ký tự")
    @Schema(description = "Ghi chú", example = "Nhớ mang sổ tiêm chủng")
    private String notes;
}
