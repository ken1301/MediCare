package com.example.medicare.feature.auth.presentation

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthRequestGateTest {
    @Test
    fun secondRequestIsRejectedUntilTheFirstRequestReleasesTheGate() {
        val gate = AuthRequestGate()

        assertTrue(gate.tryAcquire())
        assertFalse(gate.tryAcquire())

        gate.release()

        assertTrue(gate.tryAcquire())
    }
}

