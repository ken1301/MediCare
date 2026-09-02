package com.example.medicare.feature.profile.presentation

import java.time.LocalDate
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull

class ProfileValidationTest {
    @Test
    fun validProfileInput_acceptsBackendCompatibleValues() {
        assertNull(
            validateProfileUpdateInput(
                fullName = "Anne-Marie O'Connor",
                phone = "+84901234567",
                birthday = "29/02/2024",
                today = LocalDate.of(2026, 9, 2),
            )
        )
    }

    @Test
    fun profileInput_rejectsBlankOrOversizedName() {
        assertEquals("Họ và tên không được để trống", validateProfileUpdateInput("  ", "", ""))
        assertEquals(
            "Họ và tên không được vượt quá 100 ký tự",
            validateProfileUpdateInput("a".repeat(101), "", ""),
        )
    }

    @Test
    fun profileInput_rejectsInvalidPhoneAndDate() {
        assertEquals("Số điện thoại không đúng định dạng", validateProfileUpdateInput("User", "123", ""))
        assertEquals("Ngày sinh không hợp lệ", validateProfileUpdateInput("User", "", "31/02/2024"))
        assertEquals(
            "Ngày sinh không được ở tương lai",
            validateProfileUpdateInput("User", "", "03/09/2026", LocalDate.of(2026, 9, 2)),
        )
    }
}

