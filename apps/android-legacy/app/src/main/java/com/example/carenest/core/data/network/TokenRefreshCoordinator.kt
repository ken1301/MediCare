package com.example.carenest.core.data.network

import com.example.carenest.feature.auth.domain.model.AuthResponse

internal sealed interface RefreshAttempt {
    data class Success(val response: AuthResponse) : RefreshAttempt
    data object Rejected : RefreshAttempt
    data object RetryableFailure : RefreshAttempt
}

internal class TokenRefreshCoordinator(
    private val getAccessToken: () -> String?,
    private val getRefreshToken: () -> String?,
    private val getSessionGeneration: () -> Long,
    private val refresh: (String) -> RefreshAttempt,
    private val saveSession: (AuthResponse, Long) -> Boolean,
    private val expireSession: (Long) -> Boolean,
) {
    private val refreshLock = Any()
    private var lastFailedAccessToken: String? = null
    private var lastResolvedAccessToken: String? = null
    private var lastResolvedGeneration: Long? = null

    fun refreshAfterUnauthorized(failedAccessToken: String?): String? = synchronized(refreshLock) {
        val currentAccessToken = getAccessToken()?.takeIf { it.isNotBlank() } ?: return null
        val expectedGeneration = getSessionGeneration()
        if (!failedAccessToken.isNullOrBlank() && failedAccessToken != currentAccessToken) {
            return currentAccessToken
        }
        if (failedAccessToken == lastFailedAccessToken
            && currentAccessToken == lastResolvedAccessToken
            && expectedGeneration == lastResolvedGeneration
        ) {
            return currentAccessToken
        }

        val refreshToken = getRefreshToken()?.takeIf { it.isNotBlank() }
        if (refreshToken == null) {
            expireSession(expectedGeneration)
            return null
        }

        when (val attempt = refresh(refreshToken)) {
            is RefreshAttempt.Success -> {
                val auth = attempt.response
                if (auth.accessToken.isBlank() || auth.refreshToken.isBlank()) {
                    expireSession(expectedGeneration)
                    null
                } else if (saveSession(auth, expectedGeneration)) {
                    lastFailedAccessToken = failedAccessToken ?: currentAccessToken
                    lastResolvedAccessToken = auth.accessToken
                    lastResolvedGeneration = expectedGeneration
                    auth.accessToken
                } else {
                    null
                }
            }
            RefreshAttempt.Rejected -> {
                expireSession(expectedGeneration)
                null
            }
            RefreshAttempt.RetryableFailure -> null
        }
    }

    fun expireAfterRejectedRetry(rejectedAccessToken: String?): Boolean = synchronized(refreshLock) {
        val currentAccessToken = getAccessToken()?.takeIf { it.isNotBlank() } ?: return false
        if (rejectedAccessToken.isNullOrBlank() || rejectedAccessToken != currentAccessToken) {
            return false
        }
        expireSession(getSessionGeneration())
    }
}
