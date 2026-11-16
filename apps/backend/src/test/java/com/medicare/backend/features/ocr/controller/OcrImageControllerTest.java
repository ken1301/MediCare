package com.medicare.backend.features.ocr.controller;

import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.features.ai.AiGatewayClient;
import com.medicare.backend.features.ai.AiQuotaService;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.family.util.FamilySecurityUtil;
import com.medicare.backend.features.ocr.dto.request.RecognizeOcrImageRequest;
import com.medicare.backend.features.ocr.dto.response.RecognizedOcrImageDto;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OcrImageControllerTest {
    private final AiGatewayClient gateway = mock(AiGatewayClient.class);
    private final AiQuotaService quota = mock(AiQuotaService.class);
    private final FamilySecurityUtil security = mock(FamilySecurityUtil.class);
    private final OcrImageController controller = new OcrImageController(gateway, quota, security);

    private void enable() {
        ReflectionTestUtils.setField(controller, "ocrEnabled", true);
        ReflectionTestUtils.setField(controller, "vaipeEnabled", true);
    }

    @Test void defaultDisabled() {
        assertThrows(BadRequestException.class, () -> controller.recognize(new RecognizeOcrImageRequest("YWJj", true)));
        verifyNoInteractions(gateway, quota, security);
    }

    @Test void consentAndSizeRequiredBeforeProcessing() {
        enable();
        assertThrows(BadRequestException.class, () -> controller.recognize(new RecognizeOcrImageRequest("YWJj", false)));
        assertThrows(BadRequestException.class, () -> controller.recognize(new RecognizeOcrImageRequest("%%%", true)));
        String large = Base64.getEncoder().encodeToString(new byte[1048577]);
        assertThrows(BadRequestException.class, () -> controller.recognize(new RecognizeOcrImageRequest(large, true)));
        verifyNoInteractions(gateway, quota, security);
    }

    @Test void authenticatedQuotaThenRecognition() {
        enable();
        User user = mock(User.class);
        when(user.getId()).thenReturn(7L);
        when(security.getCurrentUser()).thenReturn(user);
        when(gateway.recognizeImage("YWJj")).thenReturn(new RecognizedOcrImageDto("Synthetic", "vaipe-rec64"));
        assertEquals("Synthetic", controller.recognize(new RecognizeOcrImageRequest("YWJj", true)).getData().rawText());
        var order = inOrder(quota, gateway);
        order.verify(quota).checkQuota(7L, AiQuotaService.OPERATION_OCR);
        order.verify(gateway).recognizeImage("YWJj");
    }
}
