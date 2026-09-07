package com.example.medicare.feature.family.data.repository

import com.example.medicare.feature.family.domain.model.FamilyDetailResponse
import com.example.medicare.feature.family.domain.model.FamilyMemberSummary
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
    fun requireValidFamilyId_rejectsNonPositiveIds() {
        listOf(0L, -1L).forEach { familyId ->
            assertThrows(IllegalStateException::class.java) {
                familyId.requireValidFamilyId("invalid family")
            }
        }
    }

    @Test
    fun normalized_dependentDoesNotInventFamilyMemberIdZero() {
        val response = FamilyDetailResponse(
            id = 10L,
            name = "Family",
            ownerId = 1L,
            members = listOf(
                FamilyMemberSummary(
                    id = null,
                    familyMemberId = null,
                    profileId = 42L,
                    fullName = "Dependent",
                    role = "MEMBER",
                    avatarUrl = null,
                    isChild = true,
                )
            )
        )

        val normalized = response.normalized().members.single()

        assertNull(normalized.familyMemberId)
        assertEquals(42L, normalized.profileId)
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
