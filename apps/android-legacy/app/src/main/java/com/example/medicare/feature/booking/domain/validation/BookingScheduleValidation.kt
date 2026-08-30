package com.example.medicare.feature.booking.domain.validation

import com.example.medicare.feature.booking.domain.model.BookingRequestType
import java.time.Instant

object BookingScheduleValidation {
    const val INVALID_TIME_MESSAGE = "Thời gian hẹn không hợp lệ."
    const val PAST_TIME_MESSAGE = "Thời gian hẹn phải nằm trong tương lai."
    const val LOCATION_REQUIRED_MESSAGE = "Khám trực tiếp cần có địa điểm hoặc phòng khám."

    fun validate(
        scheduledAtIso: String,
        requestType: BookingRequestType,
        confirmedLocation: String?,
        now: Instant = Instant.now()
    ): String? {
        val scheduledAt = runCatching { Instant.parse(scheduledAtIso) }.getOrNull()
            ?: return INVALID_TIME_MESSAGE
        if (!scheduledAt.isAfter(now)) return PAST_TIME_MESSAGE
        if (requestType == BookingRequestType.OFFLINE_CLINIC && confirmedLocation.isNullOrBlank()) {
            return LOCATION_REQUIRED_MESSAGE
        }
        return null
    }
}
