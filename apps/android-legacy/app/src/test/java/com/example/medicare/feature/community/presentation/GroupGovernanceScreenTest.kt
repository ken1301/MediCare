package com.example.medicare.feature.community.presentation

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupGovernanceScreenTest {
    @Test
    fun staleGovernanceLoadIsRejected() {
        assertFalse(isCurrentGovernanceLoad(requestToken = 4L, currentToken = 5L))
    }

    @Test
    fun currentGovernanceLoadIsAccepted() {
        assertTrue(isCurrentGovernanceLoad(requestToken = 5L, currentToken = 5L))
    }
}