package com.medicare.backend.features.medication.dto.request;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import com.medicare.backend.features.medication.enums.MedicationFrequency;
import java.time.LocalDate;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MedicationRequestValidationTest {

    private static ValidatorFactory validatorFactory;
    private static Validator validator;

    @BeforeAll
    static void setUpValidator() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        validator = validatorFactory.getValidator();
    }

    @AfterAll
    static void tearDownValidator() {
        validatorFactory.close();
    }

    @Test
    void createMedication_acceptsDatabaseBoundaries() {
        CreateMedicationRequest request = new CreateMedicationRequest();
        request.setMedicineName("a".repeat(200));
        request.setDosage("a".repeat(100));
        request.setNotes("a".repeat(2000));
        request.setFrequency(MedicationFrequency.DAILY);
        request.setStartDate(LocalDate.now());

        assertTrue(validator.validate(request).isEmpty());
    }

    @Test
    void createMedication_rejectsOversizedText() {
        CreateMedicationRequest request = new CreateMedicationRequest();
        request.setMedicineName("a".repeat(201));
        request.setDosage("a".repeat(101));
        request.setNotes("a".repeat(2001));
        request.setFrequency(MedicationFrequency.DAILY);
        request.setStartDate(LocalDate.now());

        Set<jakarta.validation.ConstraintViolation<CreateMedicationRequest>> violations = validator.validate(request);

        assertFalse(violations.isEmpty());
        assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("medicineName")));
        assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("dosage")));
        assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("notes")));
    }

    @Test
    void updateAndCheckIn_rejectOversizedTextWithoutRequiringOptionalFields() {
        UpdateMedicationRequest update = new UpdateMedicationRequest();
        update.setNotes("a".repeat(2001));

        CheckInMedicationRequest checkIn = new CheckInMedicationRequest();
        checkIn.setNotes("a".repeat(2001));

        assertFalse(validator.validate(update).isEmpty());
        assertFalse(validator.validate(checkIn).isEmpty());
    }

    @Test
    void medicationRequests_validateTimesPerDayBoundaries() {
        CreateMedicationRequest createNonPositive = new CreateMedicationRequest();
        createNonPositive.setTimesPerDay(0);

        CreateMedicationRequest createExcessive = new CreateMedicationRequest();
        createExcessive.setTimesPerDay(25);

        UpdateMedicationRequest updateNonPositive = new UpdateMedicationRequest();
        updateNonPositive.setTimesPerDay(-1);

        UpdateMedicationRequest updateExcessive = new UpdateMedicationRequest();
        updateExcessive.setTimesPerDay(25);

        assertTrue(validator.validate(createNonPositive).stream().anyMatch(v -> v.getPropertyPath().toString().equals("timesPerDay")));
        assertTrue(validator.validate(createExcessive).stream().anyMatch(v -> v.getPropertyPath().toString().equals("timesPerDay")));
        assertTrue(validator.validate(updateNonPositive).stream().anyMatch(v -> v.getPropertyPath().toString().equals("timesPerDay")));
        assertTrue(validator.validate(updateExcessive).stream().anyMatch(v -> v.getPropertyPath().toString().equals("timesPerDay")));
    }

    @Test
    void medicationRequests_validateTimeSlotsFormatAndSize() {
        CreateMedicationRequest invalidFormat = new CreateMedicationRequest();
        invalidFormat.setTimesPerDay(1);
        invalidFormat.setTimeSlots(java.util.List.of("8:00", "25:00", "invalid"));

        CreateMedicationRequest validFormat = new CreateMedicationRequest();
        validFormat.setMedicineName("Paracetamol");
        validFormat.setFrequency(MedicationFrequency.DAILY);
        validFormat.setStartDate(LocalDate.now());
        validFormat.setTimesPerDay(2);
        validFormat.setTimeSlots(java.util.List.of("08:00", "20:00"));

        CreateMedicationRequest oversizedList = new CreateMedicationRequest();
        oversizedList.setTimeSlots(java.util.Collections.nCopies(25, "08:00"));

        Set<jakarta.validation.ConstraintViolation<CreateMedicationRequest>> invalidFormatViolations = validator.validate(invalidFormat);
        assertFalse(invalidFormatViolations.isEmpty());
        assertTrue(invalidFormatViolations.stream().anyMatch(v -> v.getPropertyPath().toString().startsWith("timeSlots")));

        assertTrue(validator.validate(validFormat).isEmpty());

        Set<jakarta.validation.ConstraintViolation<CreateMedicationRequest>> oversizedViolations = validator.validate(oversizedList);
        assertTrue(oversizedViolations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("timeSlots")));
    }
}