package com.medicare.backend.features.appointment.dto.request;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AppointmentRequestValidationTest {

    private static Validator validator;

    @BeforeAll
    static void setUpValidator() {
        validator = Validation.buildDefaultValidatorFactory().getValidator();
    }

    @Test
    void createRequestRejectsOversizedAddressAndNotes() {
        AppointmentCreateRequest request = AppointmentCreateRequest.builder()
                .address("a".repeat(501))
                .notes("n".repeat(2001))
                .build();

        Set<ConstraintViolation<AppointmentCreateRequest>> violations = validator.validate(request);

        assertHasViolation(violations, "address", "Địa chỉ không được vượt quá 500 ký tự");
        assertHasViolation(violations, "notes", "Ghi chú không được vượt quá 2000 ký tự");
    }

    @Test
    void updateRequestRejectsOversizedAddressAndNotes() {
        AppointmentUpdateRequest request = AppointmentUpdateRequest.builder()
                .address("a".repeat(501))
                .notes("n".repeat(2001))
                .build();

        Set<ConstraintViolation<AppointmentUpdateRequest>> violations = validator.validate(request);

        assertHasViolation(violations, "address", "Địa chỉ không được vượt quá 500 ký tự");
        assertHasViolation(violations, "notes", "Ghi chú không được vượt quá 2000 ký tự");
    }

    @Test
    void notesRequestRejectsOversizedResultNotes() {
        AppointmentNotesRequest request = AppointmentNotesRequest.builder()
                .resultNotes("r".repeat(4001))
                .build();

        Set<ConstraintViolation<AppointmentNotesRequest>> violations = validator.validate(request);

        assertHasViolation(violations, "resultNotes", "Ghi chú kết quả không được vượt quá 4000 ký tự");
    }

    @Test
    void requestBoundariesAreAccepted() {
        AppointmentCreateRequest request = AppointmentCreateRequest.builder()
                .address("a".repeat(500))
                .notes("n".repeat(2000))
                .build();

        assertTrue(validator.validate(request).stream()
                .noneMatch(violation -> violation.getPropertyPath().toString().equals("address")
                        || violation.getPropertyPath().toString().equals("notes")));
    }

    private static void assertHasViolation(Set<? extends ConstraintViolation<?>> violations,
                                           String property,
                                           String message) {
        assertFalse(violations.stream().noneMatch(violation ->
                violation.getPropertyPath().toString().equals(property)
                        && violation.getMessage().equals(message)));
    }
}
