package com.medicare.backend.features.booking.dto.request;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConsultationMessageRequestValidationTest {

    private static Validator validator;

    @BeforeAll
    static void setUpValidator() {
        validator = Validation.buildDefaultValidatorFactory().getValidator();
    }

    @Test
    void messageRejectsOversizedContent() {
        SendConsultationMessageRequest request = new SendConsultationMessageRequest();
        request.setContent("m".repeat(4001));

        Set<ConstraintViolation<SendConsultationMessageRequest>> violations = validator.validate(request);

        assertHasViolation(violations, "content", "Nội dung tin nhắn không được vượt quá 4000 ký tự");
    }

    @Test
    void messageBoundaryIsAccepted() {
        SendConsultationMessageRequest request = new SendConsultationMessageRequest();
        request.setContent("m".repeat(4000));

        assertTrue(validator.validate(request).stream()
                .noneMatch(violation -> violation.getPropertyPath().toString().equals("content")));
    }

    private static void assertHasViolation(Set<? extends ConstraintViolation<?>> violations,
                                           String property,
                                           String message) {
        assertFalse(violations.stream().noneMatch(violation ->
                violation.getPropertyPath().toString().equals(property)
                        && violation.getMessage().equals(message)));
    }
}
