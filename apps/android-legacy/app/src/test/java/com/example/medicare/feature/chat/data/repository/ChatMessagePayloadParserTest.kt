package com.example.medicare.feature.chat.data.repository

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChatMessagePayloadParserTest {
    private val gson = Gson()

    @Test
    fun parseGroup_rejectsMalformedPayloadWithoutExposingRawText() {
        val result = ChatMessagePayloadParser.parseGroup(
            payload = """{"secret":"token-value","unexpected":true}""",
            currentUserId = 11L,
            gson = gson,
        )

        assertNull(result)
    }

    @Test
    fun parseFamily_rejectsBlankMessageWithoutCreatingSyntheticMessage() {
        val result = ChatMessagePayloadParser.parseFamily(
            payload = """{"_id":7,"text":"   ","createdAt":"2026-09-07T00:00:00Z","user":{"_id":11,"name":"Member"}}""",
            currentUserId = 11L,
            gson = gson,
        )

        assertNull(result)
    }

    @Test
    fun parseGroup_mapsValidPayloadToDomainMessage() {
        val result = ChatMessagePayloadParser.parseGroup(
            payload = """{"id":7,"text":"hello","createdAt":"2026-09-07T00:00:00Z","user":{"userId":11,"fullName":"Member","role":"MEMBER"}}""",
            currentUserId = 11L,
            gson = gson,
        )

        assertEquals("7", result?.id)
        assertEquals("hello", result?.text)
        assertEquals(true, result?.isMe)
    }

    @Test
    fun parseGroup_rejectsNonPositiveMessageId() {
        val result = ChatMessagePayloadParser.parseGroup(
            payload = """{"id":0,"text":"hello","createdAt":"2026-09-07T00:00:00Z","user":{"userId":11,"fullName":"Member","role":"MEMBER"}}""",
            currentUserId = 11L,
            gson = gson,
        )

        assertNull(result)
    }
}
