package com.medicare.backend.features.ocr.controller;

import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.features.ocr.dto.request.ParseOcrRequest;
import com.medicare.backend.features.ocr.service.OcrService;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class OcrControllerTest {

    private static Validator validator;

    @BeforeAll
    static void setUpValidator() {
        ValidatorFactory factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @Mock
    private OcrService ocrService;

    @InjectMocks
    private OcrController ocrController;

    @Test
    void parseOcrText_rejectsWhenOcrIsDisabledByDefault() {
        ParseOcrRequest request = new ParseOcrRequest();
        request.setRawText("Paracetamol 500mg");

        assertThrows(BadRequestException.class, () -> ocrController.parseOcrText(request));
        verifyNoInteractions(ocrService);
    }

    @Test
    void parseOcrRequest_failsValidationWhenRawTextExceedsMaxLength() {
        ParseOcrRequest request = new ParseOcrRequest();
        request.setRawText("a".repeat(10001));

        Set<ConstraintViolation<ParseOcrRequest>> violations = validator.validate(request);
        assertFalse(violations.isEmpty());
        assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("rawText")));
        assertTrue(violations.stream().anyMatch(v -> v.getMessage().equals("Văn bản OCR không được vượt quá 10000 ký tự")));
    }
}
