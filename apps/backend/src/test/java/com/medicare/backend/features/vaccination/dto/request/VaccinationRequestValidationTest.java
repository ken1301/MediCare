package com.medicare.backend.features.vaccination.dto.request;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VaccinationRequestValidationTest {

    private static Validator validator;

    @BeforeAll
    static void setUpValidator() {
        ValidatorFactory factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @Test
    @DisplayName("Valid CreateVaccinationRequest at boundary lengths passes validation")
    void validRequestAtBoundaries_passesValidation() {
        CreateVaccinationRequest request = CreateVaccinationRequest.builder()
                .vaccineName("a".repeat(200))
                .doseNumber(1)
                .status("PENDING")
                .date(LocalDate.now())
                .location("b".repeat(200))
                .notes("c".repeat(2000))
                .build();

        Set<ConstraintViolation<CreateVaccinationRequest>> violations = validator.validate(request);
        assertTrue(violations.isEmpty(), "Valid request at upper boundaries should pass validation");

        // Case-insensitive status test (lowercase / mixed case)
        CreateVaccinationRequest requestLowercaseStatus = CreateVaccinationRequest.builder()
                .vaccineName("Hexaxim")
                .doseNumber(2)
                .status("completed")
                .date(LocalDate.now())
                .location("VNVC")
                .notes("Fine")
                .build();

        Set<ConstraintViolation<CreateVaccinationRequest>> violationsLowercase = validator.validate(requestLowercaseStatus);
        assertTrue(violationsLowercase.isEmpty(), "Lowercase valid status should pass validation");

        CreateVaccinationRequest requestMixedCaseStatus = CreateVaccinationRequest.builder()
                .vaccineName("Hexaxim")
                .doseNumber(3)
                .status("Missed")
                .date(LocalDate.now())
                .build();

        Set<ConstraintViolation<CreateVaccinationRequest>> violationsMixedCase = validator.validate(requestMixedCaseStatus);
        assertTrue(violationsMixedCase.isEmpty(), "Mixed case valid status should pass validation");
    }

    @Test
    @DisplayName("Valid CreateVaccinationRequest with null optional fields passes validation")
    void validRequestWithNullOptionalFields_passesValidation() {
        CreateVaccinationRequest request = CreateVaccinationRequest.builder()
                .vaccineName("Hexaxim")
                .doseNumber(1)
                .status("COMPLETED")
                .date(LocalDate.now())
                .location(null)
                .notes(null)
                .build();

        Set<ConstraintViolation<CreateVaccinationRequest>> violations = validator.validate(request);
        assertTrue(violations.isEmpty(), "Null optional fields (location, notes) should be valid");
    }

    @Test
    @DisplayName("CreateVaccinationRequest with doseNumber <= 0 fails validation")
    void invalidDoseNumber_failsValidation() {
        CreateVaccinationRequest zeroDose = CreateVaccinationRequest.builder()
                .vaccineName("Hexaxim")
                .doseNumber(0)
                .status("PENDING")
                .date(LocalDate.now())
                .build();

        Set<ConstraintViolation<CreateVaccinationRequest>> zeroViolations = validator.validate(zeroDose);
        assertFalse(zeroViolations.isEmpty(), "doseNumber = 0 should fail validation");
        assertTrue(zeroViolations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("doseNumber")));

        CreateVaccinationRequest negativeDose = CreateVaccinationRequest.builder()
                .vaccineName("Hexaxim")
                .doseNumber(-1)
                .status("PENDING")
                .date(LocalDate.now())
                .build();

        Set<ConstraintViolation<CreateVaccinationRequest>> negViolations = validator.validate(negativeDose);
        assertFalse(negViolations.isEmpty(), "doseNumber < 0 should fail validation");
        assertTrue(negViolations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("doseNumber")));
    }

    @Test
    @DisplayName("CreateVaccinationRequest with invalid status fails validation")
    void invalidStatus_failsValidation() {
        String[] invalidStatuses = {"INVALID", "PENDING_EXTRA", "UNKNOWN", "123", "DONE"};

        for (String invalidStatus : invalidStatuses) {
            CreateVaccinationRequest request = CreateVaccinationRequest.builder()
                    .vaccineName("Hexaxim")
                    .doseNumber(1)
                    .status(invalidStatus)
                    .date(LocalDate.now())
                    .build();

            Set<ConstraintViolation<CreateVaccinationRequest>> violations = validator.validate(request);
            assertFalse(violations.isEmpty(), "Status '" + invalidStatus + "' should fail validation");
            assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("status")));
        }
    }

    @Test
    @DisplayName("CreateVaccinationRequest with oversized fields fails validation")
    void oversizedFields_failValidation() {
        CreateVaccinationRequest oversizedVaccineName = CreateVaccinationRequest.builder()
                .vaccineName("a".repeat(201))
                .doseNumber(1)
                .status("PENDING")
                .date(LocalDate.now())
                .build();

        Set<ConstraintViolation<CreateVaccinationRequest>> vaccineNameViolations = validator.validate(oversizedVaccineName);
        assertFalse(vaccineNameViolations.isEmpty(), "vaccineName > 200 characters should fail");
        assertTrue(vaccineNameViolations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("vaccineName")));

        CreateVaccinationRequest oversizedLocation = CreateVaccinationRequest.builder()
                .vaccineName("Hexaxim")
                .doseNumber(1)
                .status("PENDING")
                .date(LocalDate.now())
                .location("b".repeat(201))
                .build();

        Set<ConstraintViolation<CreateVaccinationRequest>> locationViolations = validator.validate(oversizedLocation);
        assertFalse(locationViolations.isEmpty(), "location > 200 characters should fail");
        assertTrue(locationViolations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("location")));

        CreateVaccinationRequest oversizedNotes = CreateVaccinationRequest.builder()
                .vaccineName("Hexaxim")
                .doseNumber(1)
                .status("PENDING")
                .date(LocalDate.now())
                .notes("c".repeat(2001))
                .build();

        Set<ConstraintViolation<CreateVaccinationRequest>> notesViolations = validator.validate(oversizedNotes);
        assertFalse(notesViolations.isEmpty(), "notes > 2000 characters should fail");
        assertTrue(notesViolations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("notes")));
    }

    @Test
    @DisplayName("CreateVaccinationRequest with valid doseIntervalDays passes validation")
    void validDoseIntervalDays_passesValidation() {
        CreateVaccinationRequest request = CreateVaccinationRequest.builder()
                .vaccineName("Hexaxim")
                .doseNumber(1)
                .status("PENDING")
                .date(LocalDate.now())
                .doseIntervalDays(30)
                .build();

        Set<ConstraintViolation<CreateVaccinationRequest>> violations = validator.validate(request);
        assertTrue(violations.isEmpty(), "doseIntervalDays = 30 should pass validation");
    }

    @Test
    @DisplayName("CreateVaccinationRequest with doseIntervalDays < 1 fails validation")
    void invalidDoseIntervalDays_failsValidation() {
        for (int invalidInterval : new int[]{0, -1, -30}) {
            CreateVaccinationRequest request = CreateVaccinationRequest.builder()
                    .vaccineName("Hexaxim")
                    .doseNumber(1)
                    .status("PENDING")
                    .date(LocalDate.now())
                    .doseIntervalDays(invalidInterval)
                    .build();

            Set<ConstraintViolation<CreateVaccinationRequest>> violations = validator.validate(request);
            assertFalse(violations.isEmpty(), "doseIntervalDays = " + invalidInterval + " should fail validation");
            assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("doseIntervalDays")));
        }
    }

    @Test
    @DisplayName("AdministerDoseRequest validates past/present date and field boundaries")
    void administerDoseRequest_validatesContract() {
        AdministerDoseRequest validReq = AdministerDoseRequest.builder()
                .dateAdministered(LocalDate.now())
                .location("a".repeat(200))
                .administeredBy("b".repeat(200))
                .notes("c".repeat(2000))
                .build();
        assertTrue(validator.validate(validReq).isEmpty(), "Valid AdministerDoseRequest should pass validation");

        AdministerDoseRequest futureReq = AdministerDoseRequest.builder()
                .dateAdministered(LocalDate.now().plusDays(1))
                .build();
        Set<ConstraintViolation<AdministerDoseRequest>> futureViolations = validator.validate(futureReq);
        assertFalse(futureViolations.isEmpty());
        assertTrue(futureViolations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("dateAdministered")));

        AdministerDoseRequest oversizedReq = AdministerDoseRequest.builder()
                .dateAdministered(LocalDate.now())
                .location("a".repeat(201))
                .administeredBy("b".repeat(201))
                .notes("c".repeat(2001))
                .build();
        Set<ConstraintViolation<AdministerDoseRequest>> oversizedViolations = validator.validate(oversizedReq);
        assertFalse(oversizedViolations.isEmpty());
        assertTrue(oversizedViolations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("location")));
        assertTrue(oversizedViolations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("administeredBy")));
        assertTrue(oversizedViolations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("notes")));
    }

    @Test
    @DisplayName("UpdateScheduledDoseRequest validates required date and field boundaries")
    void updateScheduledDoseRequest_validatesContract() {
        UpdateScheduledDoseRequest validRequest = UpdateScheduledDoseRequest.builder()
                .scheduledDate(LocalDate.now())
                .location("a".repeat(200))
                .notes("b".repeat(2000))
                .build();
        assertTrue(validator.validate(validRequest).isEmpty());

        UpdateScheduledDoseRequest missingDate = UpdateScheduledDoseRequest.builder().build();
        Set<ConstraintViolation<UpdateScheduledDoseRequest>> missingDateViolations = validator.validate(missingDate);
        assertFalse(missingDateViolations.isEmpty());
        assertTrue(missingDateViolations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("scheduledDate")));

        UpdateScheduledDoseRequest pastDate = UpdateScheduledDoseRequest.builder()
                .scheduledDate(LocalDate.now().minusDays(1))
                .build();
        Set<ConstraintViolation<UpdateScheduledDoseRequest>> pastDateViolations = validator.validate(pastDate);
        assertTrue(pastDateViolations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("scheduledDate")));

        UpdateScheduledDoseRequest oversized = UpdateScheduledDoseRequest.builder()
                .scheduledDate(LocalDate.now())
                .location("a".repeat(201))
                .notes("b".repeat(2001))
                .build();
        Set<ConstraintViolation<UpdateScheduledDoseRequest>> oversizedViolations = validator.validate(oversized);
        assertFalse(oversizedViolations.isEmpty());
        assertTrue(oversizedViolations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("location")));
        assertTrue(oversizedViolations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("notes")));
    }
}
