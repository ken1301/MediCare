package com.medicare.backend.features.healthprofile.dto.request;

import com.medicare.backend.features.auth.enums.Gender;
import com.medicare.backend.features.healthprofile.enums.BloodType;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HealthProfileRequestValidationTest {

    private static Validator validator;

    @BeforeAll
    static void setUpValidator() {
        ValidatorFactory factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @Nested
    @DisplayName("CreateDependentRequest Validation")
    class CreateDependentRequestTest {

        @Test
        @DisplayName("Valid CreateDependentRequest passes validation")
        void validRequest_passes() {
            CreateDependentRequest request = CreateDependentRequest.builder()
                    .familyId(1L)
                    .fullName("a".repeat(100))
                    .dateOfBirth(LocalDate.now())
                    .gender(Gender.MALE)
                    .relationship("a".repeat(50))
                    .build();

            Set<ConstraintViolation<CreateDependentRequest>> violations = validator.validate(request);
            assertTrue(violations.isEmpty(), "Valid request should have no violations");
        }

        @Test
        @DisplayName("CreateDependentRequest with oversized fullName fails")
        void oversizedFullName_fails() {
            CreateDependentRequest request = CreateDependentRequest.builder()
                    .familyId(1L)
                    .fullName("a".repeat(101))
                    .dateOfBirth(LocalDate.now())
                    .gender(Gender.MALE)
                    .relationship("Con")
                    .build();

            Set<ConstraintViolation<CreateDependentRequest>> violations = validator.validate(request);
            assertFalse(violations.isEmpty());
            assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("fullName")));
        }

        @Test
        @DisplayName("CreateDependentRequest with oversized relationship fails")
        void oversizedRelationship_fails() {
            CreateDependentRequest request = CreateDependentRequest.builder()
                    .familyId(1L)
                    .fullName("Nguyễn Văn A")
                    .dateOfBirth(LocalDate.now())
                    .gender(Gender.MALE)
                    .relationship("a".repeat(51))
                    .build();

            Set<ConstraintViolation<CreateDependentRequest>> violations = validator.validate(request);
            assertFalse(violations.isEmpty());
            assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("relationship")));
        }

        @Test
        @DisplayName("CreateDependentRequest with future dateOfBirth fails")
        void futureDateOfBirth_fails() {
            CreateDependentRequest request = CreateDependentRequest.builder()
                    .familyId(1L)
                    .fullName("Nguyễn Văn A")
                    .dateOfBirth(LocalDate.now().plusDays(1))
                    .gender(Gender.MALE)
                    .relationship("Con")
                    .build();

            Set<ConstraintViolation<CreateDependentRequest>> violations = validator.validate(request);
            assertFalse(violations.isEmpty());
            assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("dateOfBirth")));
        }
    }

    @Nested
    @DisplayName("HealthProfileCreateRequest Validation")
    class HealthProfileCreateRequestTest {

        @Test
        @DisplayName("Valid HealthProfileCreateRequest passes validation")
        void validRequest_passes() {
            HealthProfileCreateRequest request = HealthProfileCreateRequest.builder()
                    .fullName("a".repeat(100))
                    .dateOfBirth(LocalDate.now().minusYears(20))
                    .gender(Gender.FEMALE)
                    .relationship("a".repeat(50))
                    .bloodType(BloodType.O_POSITIVE)
                    .allergies("a".repeat(2000))
                    .chronicDiseases("a".repeat(2000))
                    .notes("a".repeat(2000))
                    .avatarUrl("https://example.com/avatar.jpg")
                    .isChild(false)
                    .build();

            Set<ConstraintViolation<HealthProfileCreateRequest>> violations = validator.validate(request);
            assertTrue(violations.isEmpty(), "Valid request should have no violations");
        }

        @Test
        @DisplayName("Oversized text fields fail validation")
        void oversizedTextFields_fail() {
            HealthProfileCreateRequest request = HealthProfileCreateRequest.builder()
                    .fullName("Nguyễn Văn B")
                    .dateOfBirth(LocalDate.now())
                    .gender(Gender.MALE)
                    .allergies("a".repeat(2001))
                    .chronicDiseases("a".repeat(2001))
                    .notes("a".repeat(2001))
                    .build();

            Set<ConstraintViolation<HealthProfileCreateRequest>> violations = validator.validate(request);
            assertFalse(violations.isEmpty());
            assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("allergies")));
            assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("chronicDiseases")));
            assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("notes")));
        }

        @Test
        @DisplayName("Future dateOfBirth fails validation")
        void futureDateOfBirth_fails() {
            HealthProfileCreateRequest request = HealthProfileCreateRequest.builder()
                    .fullName("Nguyễn Văn B")
                    .dateOfBirth(LocalDate.now().plusDays(1))
                    .gender(Gender.MALE)
                    .build();

            Set<ConstraintViolation<HealthProfileCreateRequest>> violations = validator.validate(request);
            assertFalse(violations.isEmpty());
            assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("dateOfBirth")));
        }
    }

    @Nested
    @DisplayName("HealthProfileUpdateRequest Validation")
    class HealthProfileUpdateRequestTest {

        @Test
        @DisplayName("Valid HealthProfileUpdateRequest passes validation")
        void validRequest_passes() {
            HealthProfileUpdateRequest request = HealthProfileUpdateRequest.builder()
                    .fullName("a".repeat(100))
                    .dateOfBirth(LocalDate.now().minusYears(10))
                    .gender(Gender.MALE)
                    .relationship("a".repeat(50))
                    .notes("a".repeat(2000))
                    .avatarUrl("https://example.com/avatar.png")
                    .build();

            Set<ConstraintViolation<HealthProfileUpdateRequest>> violations = validator.validate(request);
            assertTrue(violations.isEmpty(), "Valid request should have no violations");
        }

        @Test
        @DisplayName("Oversized notes fail validation")
        void oversizedNotes_fails() {
            HealthProfileUpdateRequest request = HealthProfileUpdateRequest.builder()
                    .fullName("Nguyễn Văn C")
                    .dateOfBirth(LocalDate.now())
                    .gender(Gender.MALE)
                    .notes("a".repeat(2001))
                    .build();

            Set<ConstraintViolation<HealthProfileUpdateRequest>> violations = validator.validate(request);
            assertFalse(violations.isEmpty());
            assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("notes")));
        }
    }

    @Nested
    @DisplayName("MedicalInfoUpdateRequest Validation")
    class MedicalInfoUpdateRequestTest {

        @Test
        @DisplayName("Valid MedicalInfoUpdateRequest with normal phone formats passes validation")
        void validRequest_passes() {
            String[] validPhones = {
                    "0912345678",
                    "+84912345678",
                    "+1 555 123 4567",
                    "090-123-4567",
                    "(024) 3825-4321",
                    "",
                    null
            };

            for (String phone : validPhones) {
                MedicalInfoUpdateRequest request = MedicalInfoUpdateRequest.builder()
                        .bloodType(BloodType.A_POSITIVE)
                        .allergies("a".repeat(2000))
                        .chronicDiseases("a".repeat(2000))
                        .emergencyContactName("a".repeat(100))
                        .emergencyContactPhone(phone)
                        .build();

                Set<ConstraintViolation<MedicalInfoUpdateRequest>> violations = validator.validate(request);
                assertTrue(violations.isEmpty(), "Phone format '" + phone + "' should be valid");
            }
        }

        @Test
        @DisplayName("Oversized emergencyContactName fails validation")
        void oversizedEmergencyContactName_fails() {
            MedicalInfoUpdateRequest request = MedicalInfoUpdateRequest.builder()
                    .emergencyContactName("a".repeat(101))
                    .build();

            Set<ConstraintViolation<MedicalInfoUpdateRequest>> violations = validator.validate(request);
            assertFalse(violations.isEmpty());
            assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("emergencyContactName")));
        }

        @Test
        @DisplayName("Oversized emergencyContactPhone fails validation")
        void oversizedEmergencyContactPhone_fails() {
            MedicalInfoUpdateRequest request = MedicalInfoUpdateRequest.builder()
                    .emergencyContactPhone("+849123456789012345678901") // 25 chars
                    .build();

            Set<ConstraintViolation<MedicalInfoUpdateRequest>> violations = validator.validate(request);
            assertFalse(violations.isEmpty());
            assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("emergencyContactPhone")));
        }

        @Test
        @DisplayName("Invalid emergencyContactPhone format fails validation")
        void invalidPhoneFormat_fails() {
            MedicalInfoUpdateRequest request = MedicalInfoUpdateRequest.builder()
                    .emergencyContactPhone("abc-def-ghij")
                    .build();

            Set<ConstraintViolation<MedicalInfoUpdateRequest>> violations = validator.validate(request);
            assertFalse(violations.isEmpty());
            assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("emergencyContactPhone")));
        }

        @Test
        @DisplayName("Oversized allergies and chronicDiseases fail validation")
        void oversizedMedicalText_fails() {
            MedicalInfoUpdateRequest request = MedicalInfoUpdateRequest.builder()
                    .allergies("a".repeat(2001))
                    .chronicDiseases("a".repeat(2001))
                    .build();

            Set<ConstraintViolation<MedicalInfoUpdateRequest>> violations = validator.validate(request);
            assertFalse(violations.isEmpty());
            assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("allergies")));
            assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("chronicDiseases")));
        }
    }
}
