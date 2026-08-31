package com.medicare.backend.features.growth.dto.request;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GrowthRecordRequestValidationTest {

    private static Validator validator;

    @BeforeAll
    static void setUpValidator() {
        ValidatorFactory factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @Test
    @DisplayName("Valid GrowthRecordCreateRequest passes validation")
    void validRequest_passes() {
        GrowthRecordCreateRequest request = GrowthRecordCreateRequest.builder()
                .recordDate(LocalDate.now())
                .weightKg(new BigDecimal("12.5"))
                .heightCm(new BigDecimal("85.0"))
                .headCircumferenceCm(new BigDecimal("46.0"))
                .notes("a".repeat(2000))
                .build();

        Set<ConstraintViolation<GrowthRecordCreateRequest>> violations = validator.validate(request);
        assertTrue(violations.isEmpty(), "Valid request should have no violations");
    }

    @Test
    @DisplayName("GrowthRecordCreateRequest with future recordDate fails validation")
    void futureRecordDate_fails() {
        GrowthRecordCreateRequest request = GrowthRecordCreateRequest.builder()
                .recordDate(LocalDate.now().plusDays(1))
                .weightKg(new BigDecimal("12.5"))
                .heightCm(new BigDecimal("85.0"))
                .notes("Bình thường")
                .build();

        Set<ConstraintViolation<GrowthRecordCreateRequest>> violations = validator.validate(request);
        assertFalse(violations.isEmpty());
        assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("recordDate")));
    }

    @Test
    @DisplayName("GrowthRecordCreateRequest with oversized notes fails validation")
    void oversizedNotes_fails() {
        GrowthRecordCreateRequest request = GrowthRecordCreateRequest.builder()
                .recordDate(LocalDate.now())
                .weightKg(new BigDecimal("12.5"))
                .heightCm(new BigDecimal("85.0"))
                .notes("a".repeat(2001))
                .build();

        Set<ConstraintViolation<GrowthRecordCreateRequest>> violations = validator.validate(request);
        assertFalse(violations.isEmpty());
        assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("notes")));
    }

    @Test
    @DisplayName("Growth measurements with database-incompatible precision fail validation")
    void excessiveMeasurementPrecision_fails() {
        GrowthRecordCreateRequest request = GrowthRecordCreateRequest.builder()
                .recordDate(LocalDate.now())
                .weightKg(new BigDecimal("12.345"))
                .heightCm(new BigDecimal("85.01"))
                .headCircumferenceCm(new BigDecimal("46.01"))
                .build();

        Set<ConstraintViolation<GrowthRecordCreateRequest>> violations = validator.validate(request);

        assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("weightKg")));
        assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("heightCm")));
        assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("headCircumferenceCm")));
    }
}
