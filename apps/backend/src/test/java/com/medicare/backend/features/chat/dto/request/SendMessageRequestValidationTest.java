package com.medicare.backend.features.chat.dto.request;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SendMessageRequestValidationTest {

    private static Validator validator;

    @BeforeAll
    static void setUpValidator() {
        validator = Validation.buildDefaultValidatorFactory().getValidator();
    }

    @Test
    void rejectsNonPositiveFamilyId() {
        SendMessageRequest request = new SendMessageRequest();
        request.setFamilyId(0L);
        request.setContent("Nội dung hợp lệ");

        Set<jakarta.validation.ConstraintViolation<SendMessageRequest>> violations = validator.validate(request);

        assertFalse(violations.isEmpty());
        assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("familyId")));
    }

    @Test
    void acceptsPositiveFamilyIdAndValidContent() {
        SendMessageRequest request = new SendMessageRequest();
        request.setFamilyId(1L);
        request.setContent("Nội dung hợp lệ");

        assertTrue(validator.validate(request).isEmpty());
    }
}
