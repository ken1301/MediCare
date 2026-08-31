package com.medicare.backend.features.ocr.dto.request;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ParseOcrRequest {
    @NotBlank(message = "Văn bản OCR không được để trống")
    @Size(max = 10000, message = "Văn bản OCR không được vượt quá 10000 ký tự")
    private String rawText;

    @NotNull(message = "Chưa nhận được xác nhận đồng ý xử lý dữ liệu y tế")
    @AssertTrue(message = "Bạn phải đồng ý cho phép xử lý dữ liệu y tế bằng AI")
    private Boolean consentGiven;
}
