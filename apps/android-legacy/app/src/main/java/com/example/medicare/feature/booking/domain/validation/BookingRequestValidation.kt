package com.example.medicare.feature.booking.domain.validation

object BookingRequestValidation {
    const val MAX_PATIENT_NOTE_LENGTH = 2000
    const val MAX_PREFERRED_SCHEDULE_LENGTH = 300

    const val PATIENT_NOTE_REQUIRED_MESSAGE = "Vui lòng mô tả ngắn nhu cầu hoặc triệu chứng trước khi gửi"
    const val PATIENT_NOTE_TOO_LONG_MESSAGE = "Mô tả nhu cầu hoặc triệu chứng không được vượt quá 2000 ký tự"
    const val PREFERRED_SCHEDULE_TOO_LONG_MESSAGE = "Khung giờ mong muốn không được vượt quá 300 ký tự"

    fun validate(preferredSchedule: String, patientNote: String): String? {
        val normalizedNote = patientNote.trim()
        if (normalizedNote.isBlank()) {
            return PATIENT_NOTE_REQUIRED_MESSAGE
        }
        if (normalizedNote.length > MAX_PATIENT_NOTE_LENGTH) {
            return PATIENT_NOTE_TOO_LONG_MESSAGE
        }
        if (preferredSchedule.trim().length > MAX_PREFERRED_SCHEDULE_LENGTH) {
            return PREFERRED_SCHEDULE_TOO_LONG_MESSAGE
        }
        return null
    }
}