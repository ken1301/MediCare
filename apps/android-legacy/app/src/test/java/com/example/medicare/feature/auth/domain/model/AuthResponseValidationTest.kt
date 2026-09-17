package com.example.medicare.feature.auth.domain.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthResponseValidationTest {
    @Test
    fun usableTokensRequireBothNonBlankCredentials() {
        assertTrue(AuthResponse("access", "refresh").hasUsableTokens())
        assertFalse(AuthResponse("", "refresh").hasUsableTokens())
        assertFalse(AuthResponse("access", " ").hasUsableTokens())
    }
}
