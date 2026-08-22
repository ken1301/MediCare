package com.example.medicare.core.presentation.navigation

const val MISSING_HEALTH_PROFILE_MESSAGE = "Vui lòng chọn hoặc tạo hồ sơ sức khỏe trước."

fun Long?.isValidHealthProfileId(): Boolean = this != null && this > 0L

fun Long?.validHealthProfileIdOrNull(): Long? = this?.takeIf { it > 0L }

fun resolveHealthProfileId(preferredId: Long?, fallbackId: Long?): Long? =
    preferredId.validHealthProfileIdOrNull() ?: fallbackId.validHealthProfileIdOrNull()
