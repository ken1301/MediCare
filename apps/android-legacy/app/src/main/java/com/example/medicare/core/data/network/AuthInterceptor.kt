package com.example.medicare.core.data.network

import com.example.medicare.core.data.storage.SecureSessionManager
import okhttp3.Interceptor
import okhttp3.Response

class AuthInterceptor(private val secureSessionManager: SecureSessionManager) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val requestBuilder = original.newBuilder()

        secureSessionManager.getAccessToken()?.takeIf { it.isNotBlank() }?.let { token ->
            requestBuilder.header("Authorization", "Bearer $token")
        }

        val urlPath = original.url.encodedPath.removePrefix("/api/v1")
        secureSessionManager.getFamilyId()?.takeIf { it.isNotBlank() }?.let { familyId ->
            if (shouldAttachActiveFamilyHeader(urlPath)) {
                requestBuilder.header("X-Family-Id", familyId)
            }
        }

        return chain.proceed(requestBuilder.build())
    }
}

internal fun shouldAttachActiveFamilyHeader(url: String): Boolean {
    val excludedPrefixes = listOf(
        "/auth",
        "/media",
        "/articles",
        "/communities",
        "/posts",
        "/admin",
        "/families/my-list",
        "/families/join-by-code",
        "/families/join-by-qr",
    )
    return excludedPrefixes.none { prefix ->
        url == prefix || url.startsWith("$prefix/")
    }
}
