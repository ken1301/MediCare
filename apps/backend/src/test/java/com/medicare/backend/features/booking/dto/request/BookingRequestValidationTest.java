package com.medicare.backend.features.booking.dto.request;

import com.medicare.backend.features.booking.enums.BookingRequestType;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BookingRequestValidationTest {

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
    void createBookingRequest_rejectsNonPositiveDoctorAndHealthProfileId() {
        CreateBookingRequest invalidReq = new CreateBookingRequest();
        invalidReq.setDoctorId(0L);
        invalidReq.setHealthProfileId(-5L);
        invalidReq.setRequestType(BookingRequestType.ONLINE_CHAT);
        invalidReq.setNote("Valid note");

        Set<ConstraintViolation<CreateBookingRequest>> violations = validator.validate(invalidReq);

        assertFalse(violations.isEmpty());
        assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("doctorId")));
        assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("healthProfileId")));
    }

    @Test
    void createBookingRequest_acceptsPositiveIds() {
        CreateBookingRequest validReq = new CreateBookingRequest();
        validReq.setDoctorId(10L);
        validReq.setHealthProfileId(20L);
        validReq.setRequestType(BookingRequestType.ONLINE_CHAT);
        validReq.setNote("Valid note");

        Set<ConstraintViolation<CreateBookingRequest>> violations = validator.validate(validReq);

        assertTrue(violations.isEmpty());
    }

    @Test
    void confirmBookingScheduleRequest_rejectsPastScheduledAt() {
        ConfirmBookingScheduleRequest pastReq = new ConfirmBookingScheduleRequest();
        pastReq.setScheduledAt(Instant.now().minusSeconds(3600));

        Set<ConstraintViolation<ConfirmBookingScheduleRequest>> violations = validator.validate(pastReq);

        assertFalse(violations.isEmpty());
        assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("scheduledAt")));
    }

    @Test
    void confirmBookingScheduleRequest_acceptsFutureScheduledAtAndValidBoundaries() {
        ConfirmBookingScheduleRequest validReq = new ConfirmBookingScheduleRequest();
        validReq.setScheduledAt(Instant.now().plusSeconds(3600));
        validReq.setConfirmedLocation("a".repeat(300));
        validReq.setConfirmedNote("b".repeat(2000));

        Set<ConstraintViolation<ConfirmBookingScheduleRequest>> violations = validator.validate(validReq);

        assertTrue(violations.isEmpty());
    }
}
