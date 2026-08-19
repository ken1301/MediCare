package com.example.carenest.core.presentation.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileAccessGuardTest {

    @Test
    fun isValidHealthProfileId_returnsFalseForNullAndNonPositiveIds() {
        assertFalse((null as Long?).isValidHealthProfileId())
        assertFalse(0L.isValidHealthProfileId())
        assertFalse((-1L).isValidHealthProfileId())
    }

    @Test
    fun isValidHealthProfileId_returnsTrueForPositiveId() {
        assertTrue(42L.isValidHealthProfileId())
    }

    @Test
    fun validHealthProfileIdOrNull_filtersInvalidIds() {
        assertNull((null as Long?).validHealthProfileIdOrNull())
        assertNull(0L.validHealthProfileIdOrNull())
        assertNull((-1L).validHealthProfileIdOrNull())
        assertEquals(42L, 42L.validHealthProfileIdOrNull())
    }

    @Test
    fun resolveHealthProfileId_prefersValidTaskIdAndFallsBackToCurrentProfile() {
        assertEquals(9L, resolveHealthProfileId(9L, 4L))
        assertEquals(4L, resolveHealthProfileId(0L, 4L))
        assertEquals(4L, resolveHealthProfileId(null, 4L))
        assertNull(resolveHealthProfileId(-1L, 0L))
    }
}
