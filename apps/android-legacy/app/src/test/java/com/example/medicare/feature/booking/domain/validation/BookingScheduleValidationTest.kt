package com.example.medicare.feature.booking.domain.validation

import com.example.medicare.feature.booking.domain.model.BookingRequestType
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BookingScheduleValidationTest {
    private val now = Instant.parse("2026-08-30T10:00:00Z")

    @Test
    fun validate_acceptsFutureOnlineScheduleWithoutLocation() {
        assertNull(
            BookingScheduleValidation.validate(
                scheduledAtIso = "2026-08-30T10:01:00Z",
                requestType = BookingRequestType.ONLINE_CHAT,
                confirmedLocation = null,
                now = now
            )
        )
    }

    @Test
    fun validate_rejectsMalformedTimestamp() {
        assertEquals(
            BookingScheduleValidation.INVALID_TIME_MESSAGE,
            BookingScheduleValidation.validate(
                scheduledAtIso = "not-a-timestamp",
                requestType = BookingRequestType.ONLINE_CHAT,
                confirmedLocation = null,
                now = now
            )
        )
    }

    @Test
    fun validate_rejectsPastTimestamp() {
        assertEquals(
            BookingScheduleValidation.PAST_TIME_MESSAGE,
            BookingScheduleValidation.validate(
                scheduledAtIso = "2026-08-30T09:59:59Z",
                requestType = BookingRequestType.ONLINE_CHAT,
                confirmedLocation = "Meet",
                now = now
            )
        )
    }

    @Test
    fun validate_requiresLocationForOfflineClinic() {
        assertEquals(
            BookingScheduleValidation.LOCATION_REQUIRED_MESSAGE,
            BookingScheduleValidation.validate(
                scheduledAtIso = "2026-08-30T10:01:00Z",
                requestType = BookingRequestType.OFFLINE_CLINIC,
                confirmedLocation = "  ",
                now = now
            )
        )
    }

    @Test
    fun validate_rejectsLocationLongerThanServerContract() {
        assertEquals(
            BookingScheduleValidation.LOCATION_TOO_LONG_MESSAGE,
            BookingScheduleValidation.validate(
                scheduledAtIso = "2026-08-30T10:01:00Z",
                requestType = BookingRequestType.ONLINE_CHAT,
                confirmedLocation = "x".repeat(BookingScheduleValidation.MAX_LOCATION_LENGTH + 1),
                now = now
            )
        )
    }

    @Test
    fun validate_rejectsNoteLongerThanServerContract() {
        assertEquals(
            BookingScheduleValidation.NOTE_TOO_LONG_MESSAGE,
            BookingScheduleValidation.validate(
                scheduledAtIso = "2026-08-30T10:01:00Z",
                requestType = BookingRequestType.ONLINE_CHAT,
                confirmedLocation = null,
                confirmedNote = "x".repeat(BookingScheduleValidation.MAX_NOTE_LENGTH + 1),
                now = now
            )
        )
    }
}
