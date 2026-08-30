package com.medicare.backend.features.auth.dto.request;

import com.medicare.backend.features.auth.dto.request.UpdateUserRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AuthRequestValidationTest {

    private static Validator validator;

    @BeforeAll
    static void setUpValidator() {
        ValidatorFactory factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @Test
    void validUpdateUserRequest_passesValidation() {
        UpdateUserRequest request = request("Nguyen Van A", "0912345678", LocalDate.now());

        assertTrue(validator.validate(request).isEmpty());
    }

    @Test
    void oversizedFullName_failsValidation() {
        Set<ConstraintViolation<UpdateUserRequest>> violations = validator.validate(
                request("a".repeat(101), "0912345678", LocalDate.now())
        );

        assertTrue(hasViolation(violations, "fullName"));
    }

    @Test
    void invalidPhone_failsValidation() {
        Set<ConstraintViolation<UpdateUserRequest>> violations = validator.validate(
                request("Nguyen Van A", "not-a-phone", LocalDate.now())
        );

        assertTrue(hasViolation(violations, "phone"));
    }

    @Test
    void futureDateOfBirth_failsValidation() {
        Set<ConstraintViolation<UpdateUserRequest>> violations = validator.validate(
                request("Nguyen Van A", "0912345678", LocalDate.now().plusDays(1))
        );

        assertTrue(hasViolation(violations, "dateOfBirth"));
    }

    private static UpdateUserRequest request(String fullName, String phone, LocalDate dateOfBirth) {
        UpdateUserRequest request = new UpdateUserRequest();
        request.setFullName(fullName);
        request.setPhone(phone);
        request.setDateOfBirth(dateOfBirth);
        return request;
    }

    private static boolean hasViolation(Set<ConstraintViolation<UpdateUserRequest>> violations, String field) {
        assertFalse(violations.isEmpty());
        return violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals(field));
    }
}
