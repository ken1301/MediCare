package com.example.medicare.core.data.network

import com.example.medicare.core.data.storage.SecureSessionManager
import com.example.medicare.core.data.network.ApiResponse
import com.example.medicare.feature.auth.domain.model.AuthResponse
import com.example.medicare.feature.auth.domain.model.RefreshTokenRequest
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.runBlocking
import okhttp3.Authenticator
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.Route

class TokenAuthenticator(
    private val secureSessionManager: SecureSessionManager,
    private val baseUrl: String,
) : Authenticator {
    private val gson = Gson()
    private val refreshClient = OkHttpClient.Builder().build()
    private val refreshCoordinator = TokenRefreshCoordinator(
        getAccessToken = secureSessionManager::getAccessToken,
        getRefreshToken = secureSessionManager::getRefreshToken,
        getSessionGeneration = secureSessionManager::getSessionGeneration,
        refresh = ::refreshAccessToken,
        saveSession = { auth, expectedGeneration ->
            runBlocking {
                secureSessionManager.saveSession(
                    auth.accessToken,
                    auth.refreshToken,
                    expectedGeneration = expectedGeneration,
                )
            }
        },
        expireSession = secureSessionManager::expireSession,
    )

    override fun authenticate(route: Route?, response: Response): Request? {
        // A 401 from an unauthenticated/public request must not refresh or expire the user session.
        val rejectedAccessToken = response.request.bearerToken() ?: return null
        if (responseCount(response) >= 2) {
            refreshCoordinator.expireAfterRejectedRetry(rejectedAccessToken)
            return null
        }

        val accessToken = refreshCoordinator.refreshAfterUnauthorized(rejectedAccessToken) ?: return null

        return response.request.newBuilder()
            .header("Authorization", "Bearer $accessToken")
            .build()
    }

    private fun refreshAccessToken(refreshToken: String): RefreshAttempt {
        val body = gson.toJson(RefreshTokenRequest(refreshToken))
            .toRequestBody("application/json; charset=utf-8".toMediaType())
        val request = Request.Builder()
            .url("${baseUrl.trimEnd('/')}/api/v1/auth/refresh")
            .post(body)
            .build()

        return try {
            refreshClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return classifyRefreshFailure(response.code)
                }
                val type = object : TypeToken<ApiResponse<AuthResponse>>() {}.type
                val envelope: ApiResponse<AuthResponse> = gson.fromJson(response.body?.string(), type)
                val auth = envelope.data
                if (envelope.success && auth != null) {
                    RefreshAttempt.Success(auth)
                } else {
                    RefreshAttempt.Rejected
                }
            }
        } catch (_: Exception) {
            RefreshAttempt.RetryableFailure
        }
    }

    private fun responseCount(response: Response): Int {
        var count = 1
        var prior = response.priorResponse
        while (prior != null) {
            count++
            prior = prior.priorResponse
        }
        return count
    }
}

internal fun Request.bearerToken(): String? = header("Authorization")
    ?.takeIf { it.startsWith("Bearer ", ignoreCase = true) }
    ?.substringAfter(' ')
    ?.trim()
    ?.takeIf { it.isNotBlank() }

internal fun classifyRefreshFailure(statusCode: Int): RefreshAttempt =
    if (statusCode == 400 || statusCode == 401 || statusCode == 403) {
        RefreshAttempt.Rejected
    } else {
        RefreshAttempt.RetryableFailure
    }
