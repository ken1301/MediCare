package com.example.medicare.core.data.network

import com.example.medicare.feature.auth.domain.model.AuthResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

class TokenRefreshCoordinatorTest {
    @Test
    fun concurrentUnauthorizedRequestsShareOneRefresh() {
        val accessToken = AtomicReference("old-access")
        val refreshCalls = AtomicInteger(0)
        val coordinator = TokenRefreshCoordinator(
            getAccessToken = accessToken::get,
            getRefreshToken = { "refresh-1" },
            getSessionGeneration = { 4L },
            refresh = {
                refreshCalls.incrementAndGet()
                RefreshAttempt.Success(AuthResponse("new-access", "refresh-2"))
            },
            saveSession = { auth, generation ->
                assertEquals(4L, generation)
                accessToken.set(auth.accessToken)
                true
            },
            expireSession = { false },
        )
        val workers = Executors.newFixedThreadPool(8)
        val start = CountDownLatch(1)

        try {
            val results = (1..8).map {
                workers.submit<String?> {
                    start.await()
                    coordinator.refreshAfterUnauthorized("old-access")
                }
            }
            start.countDown()

            assertTrue(results.all { it.get(2, TimeUnit.SECONDS) == "new-access" })
            assertEquals(1, refreshCalls.get())
        } finally {
            workers.shutdownNow()
        }
    }

    @Test
    fun concurrentRequestsDoNotRefreshTwiceWhenAccessTokenValueIsReused() {
        val refreshCalls = AtomicInteger(0)
        val coordinator = TokenRefreshCoordinator(
            getAccessToken = { "same-access" },
            getRefreshToken = { "refresh-token" },
            getSessionGeneration = { 5L },
            refresh = {
                refreshCalls.incrementAndGet()
                RefreshAttempt.Success(AuthResponse("same-access", "rotated-refresh"))
            },
            saveSession = { _, _ -> true },
            expireSession = { false },
        )

        assertEquals("same-access", coordinator.refreshAfterUnauthorized("same-access"))
        assertEquals("same-access", coordinator.refreshAfterUnauthorized("same-access"))
        assertEquals(1, refreshCalls.get())
    }

    @Test
    fun refreshHttpFailuresDifferentiateExpiredCredentialsFromTransientServerErrors() {
        assertEquals(RefreshAttempt.Rejected, classifyRefreshFailure(401))
        assertEquals(RefreshAttempt.RetryableFailure, classifyRefreshFailure(429))
        assertEquals(RefreshAttempt.RetryableFailure, classifyRefreshFailure(500))
        assertEquals(RefreshAttempt.RetryableFailure, classifyRefreshFailure(503))
    }

    @Test
    fun rejectedRefreshExpiresCurrentSession() {
        val expireCalls = AtomicInteger(0)
        val coordinator = coordinator(
            refresh = { RefreshAttempt.Rejected },
            expire = {
                expireCalls.incrementAndGet()
                true
            },
        )

        assertNull(coordinator.refreshAfterUnauthorized("old-access"))
        assertEquals(1, expireCalls.get())
    }

    @Test
    fun missingRefreshTokenExpiresOtherwiseAuthenticatedSession() {
        val expireCalls = AtomicInteger(0)
        val coordinator = TokenRefreshCoordinator(
            getAccessToken = { "old-access" },
            getRefreshToken = { null },
            getSessionGeneration = { 3L },
            refresh = { error("refresh must not be called") },
            saveSession = { _, _ -> error("save must not be called") },
            expireSession = {
                expireCalls.incrementAndGet()
                true
            },
        )

        assertNull(coordinator.refreshAfterUnauthorized("old-access"))
        assertEquals(1, expireCalls.get())
    }

    @Test
    fun malformedSuccessfulRefreshExpiresSession() {
        val expireCalls = AtomicInteger(0)
        val coordinator = coordinator(
            refresh = { RefreshAttempt.Success(AuthResponse("", "rotated-refresh")) },
            expire = {
                expireCalls.incrementAndGet()
                true
            },
        )

        assertNull(coordinator.refreshAfterUnauthorized("old-access"))
        assertEquals(1, expireCalls.get())
    }

    @Test
    fun retryableRefreshFailurePreservesSessionForLaterRetry() {
        val expireCalls = AtomicInteger(0)
        val coordinator = coordinator(
            refresh = { RefreshAttempt.RetryableFailure },
            expire = {
                expireCalls.incrementAndGet()
                true
            },
        )

        assertNull(coordinator.refreshAfterUnauthorized("old-access"))
        assertEquals(0, expireCalls.get())
    }

    @Test
    fun staleRefreshCannotOverwriteOrExpireNewSession() {
        val accessToken = AtomicReference("old-access")
        val expireCalls = AtomicInteger(0)
        val coordinator = TokenRefreshCoordinator(
            getAccessToken = accessToken::get,
            getRefreshToken = { "refresh-1" },
            getSessionGeneration = { 7L },
            refresh = { RefreshAttempt.Success(AuthResponse("refreshed-access", "refresh-2")) },
            saveSession = { _, _ ->
                accessToken.set("new-login-access")
                false
            },
            expireSession = {
                expireCalls.incrementAndGet()
                true
            },
        )

        assertNull(coordinator.refreshAfterUnauthorized("old-access"))
        assertEquals("new-login-access", accessToken.get())
        assertEquals(0, expireCalls.get())
    }

    @Test
    fun rejectedRetryOnlyExpiresTheTokenThatIsStillCurrent() {
        val expireCalls = AtomicInteger(0)
        val coordinator = coordinator(
            refresh = { RefreshAttempt.RetryableFailure },
            expire = {
                expireCalls.incrementAndGet()
                true
            },
        )

        assertFalse(coordinator.expireAfterRejectedRetry("stale-access"))
        assertTrue(coordinator.expireAfterRejectedRetry("old-access"))
        assertEquals(1, expireCalls.get())
    }

    private fun coordinator(
        refresh: (String) -> RefreshAttempt,
        expire: (Long) -> Boolean,
    ) = TokenRefreshCoordinator(
        getAccessToken = { "old-access" },
        getRefreshToken = { "refresh-1" },
        getSessionGeneration = { 3L },
        refresh = refresh,
        saveSession = { _, _ -> true },
        expireSession = expire,
    )
}
