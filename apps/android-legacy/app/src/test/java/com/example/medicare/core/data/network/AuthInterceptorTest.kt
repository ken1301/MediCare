package com.example.medicare.core.data.network

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthInterceptorTest {
    @Test
    fun familyHeaderIsSuppressedForRoutesThatDoNotUseActiveFamilyContext() {
        val excludedRoutes = listOf(
            "/auth/login",
            "/media/files/42",
            "/articles/v2",
            "/communities/v2",
            "/posts/42/comments",
            "/admin/reports/v2",
            "/families/my-list/v2",
            "/families/join-by-code",
            "/families/join-by-qr",
        )

        excludedRoutes.forEach { route ->
            assertFalse("family header must be suppressed for $route", shouldAttachActiveFamilyHeader(route))
        }
    }

    @Test
    fun familyHeaderIsAllowedForFamilyScopedRoutes() {
        val familyScopedRoutes = listOf(
            "/families/42/health-profiles",
            "/health-profiles/7/medications",
            "/appointments/upcoming/v2",
            "/dashboard",
        )

        familyScopedRoutes.forEach { route ->
            assertTrue("family header must be allowed for $route", shouldAttachActiveFamilyHeader(route))
        }
    }

    @Test
    fun familyHeaderExclusionsMatchPathSegmentsInsteadOfPrefixes() {
        val nearMissRoutes = listOf(
            "/authentic",
            "/communities-public",
            "/families/my-listing",
            "/postshelf",
        )

        nearMissRoutes.forEach { route ->
            assertTrue("family header must remain available for $route", shouldAttachActiveFamilyHeader(route))
        }
    }
}
