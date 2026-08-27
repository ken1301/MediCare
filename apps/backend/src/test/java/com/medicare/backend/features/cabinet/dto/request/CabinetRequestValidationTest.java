package com.medicare.backend.features.cabinet.dto.request;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertTrue;

class CabinetRequestValidationTest {

    private static Validator validator;

    @BeforeAll
    static void setUpValidator() {
        validator = Validation.buildDefaultValidatorFactory().getValidator();
    }

    @Test
    void rejectsNonPositiveFamilyId() {
        CabinetCreateRequest request = CabinetCreateRequest.builder()
                .familyId(0L)
                .build();

        Set<ConstraintViolation<CabinetCreateRequest>> violations = validator.validate(request);

        assertTrue(violations.stream().anyMatch(v ->
                v.getPropertyPath().toString().equals("familyId")
                        && v.getMessage().equals("Mã gia đình phải là số dương")));
    }
}
