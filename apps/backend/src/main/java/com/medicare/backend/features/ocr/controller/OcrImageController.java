package com.medicare.backend.features.ocr.controller;

import com.medicare.backend.core.api.ApiResponse;
import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.core.exception.UpstreamServiceException;
import com.medicare.backend.features.ai.AiGatewayClient;
import com.medicare.backend.features.ai.AiQuotaService;
import com.medicare.backend.features.family.util.FamilySecurityUtil;
import com.medicare.backend.features.ocr.dto.request.RecognizeOcrImageRequest;
import com.medicare.backend.features.ocr.dto.response.RecognizedOcrImageDto;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.Base64;

@RestController
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('USER', 'DOCTOR', 'ADMIN')")
public class OcrImageController {
    private final AiGatewayClient gateway;
    private final AiQuotaService quota;
    private final FamilySecurityUtil security;

    @Value("${app.features.ocr-enabled:false}")
    private boolean ocrEnabled;
    @Value("${app.ocr.vaipe-enabled:false}")
    private boolean vaipeEnabled;

    @PostMapping("/ocr/image")
    public ApiResponse<RecognizedOcrImageDto> recognize(@Valid @RequestBody RecognizeOcrImageRequest request) {
        if (!ocrEnabled || !vaipeEnabled) throw BadRequestException.internal("VAIPe image recognition is disabled.");
        if (!Boolean.TRUE.equals(request.consentGiven())) throw BadRequestException.internal("Image processing requires consent.");
        byte[] image;
        try {
            image = Base64.getDecoder().decode(request.imageBase64());
        } catch (IllegalArgumentException ex) {
            throw BadRequestException.internal("Invalid image encoding.");
        }
        if (image.length == 0 || image.length > 1048576) throw BadRequestException.internal("Image must be at most 1 MiB.");
        quota.checkQuota(security.getCurrentUser().getId(), AiQuotaService.OPERATION_OCR);
        RecognizedOcrImageDto result = gateway.recognizeImage(request.imageBase64());
        if (result == null || result.rawText() == null || result.rawText().length() > 10000
                || !"vaipe-rec64".equals(result.engine())) {
            throw new UpstreamServiceException("Invalid VAIPe recognition response.");
        }
        return ApiResponse.success("Image recognized; review before parsing or saving.", result);
    }
}
