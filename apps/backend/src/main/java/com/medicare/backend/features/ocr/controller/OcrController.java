package com.medicare.backend.features.ocr.controller;

import com.medicare.backend.core.api.ApiResponse;
import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.features.ocr.dto.request.ParseOcrRequest;
import com.medicare.backend.features.ocr.dto.response.ParsedMedicationDto;
import com.medicare.backend.features.ocr.service.OcrService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/ocr")
@RequiredArgsConstructor
@org.springframework.security.access.prepost.PreAuthorize("hasAnyRole('USER', 'DOCTOR', 'ADMIN')")
public class OcrController {

    private final OcrService ocrService;

    @Value("${app.features.ocr-enabled:false}")
    private boolean ocrEnabled;

    @Operation(
            summary = "Parse medicine prescription text",
            description = "Parse OCR text into structured medication data for user confirmation before saving"
    )
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Parsed successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid text or OCR disabled"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Authentication required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "422", description = "Unable to parse text")
    })
    @PostMapping("/parse")
    public ResponseEntity<ApiResponse<List<ParsedMedicationDto>>> parseOcrText(
            @RequestBody @Valid ParseOcrRequest request,
            @org.springframework.web.bind.annotation.RequestHeader(
                    name = "X-Idempotency-Key",
                    required = false
            ) String idempotencyKey) {
        if (!ocrEnabled) {
            throw BadRequestException.internal("OCR is disabled. Enable OCR and configure the AI provider before use.");
        }

        List<ParsedMedicationDto> medications = ocrService.parseRawTextToMedications(request, idempotencyKey);
        return ResponseEntity.ok(ApiResponse.success("OCR medication parsing completed", medications));
    }
}
