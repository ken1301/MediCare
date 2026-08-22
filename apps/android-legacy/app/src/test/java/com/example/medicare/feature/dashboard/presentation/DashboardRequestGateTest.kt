package com.example.medicare.feature.dashboard.presentation

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DashboardRequestGateTest {
    @Test
    fun invalidatingSelectionMakesPreviousRequestStale() {
        val gate = DashboardRequestGate()
        val first = gate.next()
        val second = gate.next()

        assertFalse(gate.isCurrent(first))
        assertTrue(gate.isCurrent(second))
    }

    @Test
    fun requestIdsRemainOrderedAcrossRapidSelections() {
        val gate = DashboardRequestGate()
        val ids = (1..4).map { gate.next() }

        assertTrue(ids.zipWithNext().all { (older, newer) -> newer > older })
        assertTrue(gate.isCurrent(ids.last()))
    }
}
