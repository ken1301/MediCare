package com.example.carenest.core.data.storage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionGenerationTest {
    @Test
    fun currentRefreshExecutesAndReturnsResult() {
        val generation = SessionGeneration()
        val current = generation.startSession { generation.current() }
        var writes = 0

        val result = generation.executeIfCurrent(current) {
            writes += 1
            "accepted"
        }

        assertEquals("accepted", result)
        assertEquals(1, writes)
    }

    @Test
    fun staleRefreshAfterLogoutDoesNotExecuteCallback() {
        val generation = SessionGeneration()
        val stale = generation.startSession { generation.current() }
        generation.invalidate { Unit }
        var writes = 0

        val result = generation.executeIfCurrent(stale) { writes += 1 }

        assertNull(result)
        assertEquals(0, writes)
    }

    @Test
    fun staleRefreshCannotReuseGenerationAfterNewLogin() {
        val generation = SessionGeneration()
        val old = generation.startSession { generation.current() }
        generation.invalidate { Unit }
        val fresh = generation.startSession { generation.current() }

        assertTrue(fresh > old)
        assertFalse(generation.executeIfCurrent(old) { true } ?: false)
    }

    @Test
    fun onlyCurrentGenerationCanExpireSession() {
        val generation = SessionGeneration()
        val stale = generation.startSession { generation.current() }
        val current = generation.startSession { generation.current() }
        var expirations = 0

        assertNull(generation.invalidateIfCurrent(stale) { expirations += 1 })
        assertEquals(0, expirations)
        assertEquals(Unit, generation.invalidateIfCurrent(current) { expirations += 1 })
        assertEquals(1, expirations)
        assertTrue(generation.current() > current)
    }
}
