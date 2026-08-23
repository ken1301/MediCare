package com.medicare.backend.features.ocr.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ParseOcrRequest {
    @NotBlank(message = "Văn bản OCR không được để trống")
    @Size(max = 10000, message = "Văn bản OCR không được vượt quá 10000 ký tự")
    private String rawText;
}
