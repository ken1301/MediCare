package com.medicare.backend.features.vaccination.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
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
public class AdministerDoseRequest {

    @NotNull(message = "Ngày tiêm không được để trống")
    @PastOrPresent(message = "Ngày tiêm không được ở tương lai")
    @Schema(description = "Ngày thực tế đã tiêm", example = "2023-11-01")
    private LocalDate dateAdministered;

    @Size(max = 200, message = "Địa điểm tiêm không được vượt quá 200 ký tự")
    @Schema(description = "Địa điểm tiêm", example = "VNVC Hoàng Văn Thụ")
    private String location;

    @Size(max = 200, message = "Người thực hiện tiêm không được vượt quá 200 ký tự")
    @Schema(description = "Người thực hiện tiêm", example = "BS. Nguyễn Văn A")
    private String administeredBy;

    @Size(max = 2000, message = "Ghi chú sau tiêm không được vượt quá 2000 ký tự")
    @Schema(description = "Ghi chú sau tiêm", example = "Bé khóc nhiều, không sốt")
    private String notes;
}
