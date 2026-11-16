package com.medicare.backend.features.ocr.dto.request;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record RecognizeOcrImageRequest(
        @NotBlank @Size(max = 1398104) String imageBase64,
        @NotNull @AssertTrue Boolean consentGiven) {
}
