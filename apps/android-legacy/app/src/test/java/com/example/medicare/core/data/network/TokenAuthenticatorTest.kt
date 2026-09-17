package com.example.medicare.core.data.network

import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TokenAuthenticatorTest {
    @Test
    fun requestWithoutBearerTokenIsNotEligibleForRefresh() {
        val request = Request.Builder()
            .url("https://api.example.test/api/v1/posts/public")
            .build()

        assertNull(request.bearerToken())
    }

    @Test
    fun bearerTokenParserAcceptsCaseInsensitiveSchemeAndTrimsValue() {
        val request = Request.Builder()
            .url("https://api.example.test/api/v1/health")
            .header("Authorization", "bearer  access-token  ")
            .build()

        assertEquals("access-token", request.bearerToken())
    }
}
