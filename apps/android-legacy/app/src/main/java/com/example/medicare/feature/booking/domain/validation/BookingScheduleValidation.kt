package com.example.medicare.feature.booking.domain.validation

import com.example.medicare.feature.booking.domain.model.BookingRequestType
import java.time.Instant

object BookingScheduleValidation {
    const val INVALID_TIME_MESSAGE = "Thời gian hẹn không hợp lệ."
    const val PAST_TIME_MESSAGE = "Thời gian hẹn phải nằm trong tương lai."
    const val LOCATION_REQUIRED_MESSAGE = "Khám trực tiếp cần có địa điểm hoặc phòng khám."
    const val LOCATION_TOO_LONG_MESSAGE = "Địa điểm không được vượt quá 300 ký tự."
    const val NOTE_TOO_LONG_MESSAGE = "Hướng dẫn thêm không được vượt quá 2000 ký tự."
    const val MAX_LOCATION_LENGTH = 300
    const val MAX_NOTE_LENGTH = 2000

    fun validate(
        scheduledAtIso: String,
        requestType: BookingRequestType,
        confirmedLocation: String?,
        confirmedNote: String? = null,
        now: Instant = Instant.now()
    ): String? {
        validatePayload(scheduledAtIso, confirmedLocation, confirmedNote, now)?.let { return it }
        if (requestType == BookingRequestType.OFFLINE_CLINIC && confirmedLocation.isNullOrBlank()) {
            return LOCATION_REQUIRED_MESSAGE
        }
        return null
    }

    fun validatePayload(
        scheduledAtIso: String,
        confirmedLocation: String?,
        confirmedNote: String?,
        now: Instant = Instant.now()
    ): String? {
        val scheduledAt = runCatching { Instant.parse(scheduledAtIso) }.getOrNull()
            ?: return INVALID_TIME_MESSAGE
        if (!scheduledAt.isAfter(now)) return PAST_TIME_MESSAGE
        if (confirmedLocation != null && confirmedLocation.length > MAX_LOCATION_LENGTH) {
            return LOCATION_TOO_LONG_MESSAGE
        }
        if (confirmedNote != null && confirmedNote.length > MAX_NOTE_LENGTH) {
            return NOTE_TOO_LONG_MESSAGE
        }
        return null
    }
}
