package com.example.medicare.feature.family.data.repository

import com.example.medicare.feature.family.domain.model.UpdateProfileDetailsRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class FamilyRepositoryContractTest {
    @Test
    fun requireValidProfileId_acceptsPositiveId() {
        assertEquals(12L, 12L.requireValidProfileId("invalid profile"))
    }

    @Test
    fun requireValidProfileId_rejectsMissingAndNonPositiveIds() {
        listOf<Long?>(null, 0L, -1L).forEach { profileId ->
            assertThrows(IllegalStateException::class.java) {
                profileId.requireValidProfileId("invalid profile")
            }
        }
    }

    @Test
    fun profileUpdate_omitsProfileTypeChangeByDefault() {
        val request = UpdateProfileDetailsRequest(
            fullName = "Dependent",
            dateOfBirth = "2020-01-01",
            gender = "OTHER",
            relationship = "Child",
            height = null,
            weight = null,
        )

        assertNull(request.isChild)
    }
}
