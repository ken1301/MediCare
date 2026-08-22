package com.example.medicare.feature.dashboard.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class DashboardModelsTest {

    @Test
    fun memberSelectorPrefersProfileId() {
        assertEquals("profile:42", dashboardMemberSelectorId(profileId = 42L, familyMemberId = 7L))
    }

    @Test
    fun memberSelectorFallsBackToNamespacedFamilyMemberId() {
        val selector = dashboardMemberSelectorId(profileId = null, familyMemberId = 42L)

        assertEquals("member:42", selector)
        assertNotEquals(dashboardMemberSelectorId(profileId = 42L, familyMemberId = 7L), selector)
    }
}
