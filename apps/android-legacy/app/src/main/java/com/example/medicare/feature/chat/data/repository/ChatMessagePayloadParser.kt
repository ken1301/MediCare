package com.example.medicare.feature.chat.data.repository

import com.example.medicare.feature.chat.domain.model.ChatMessage
import com.example.medicare.feature.community.data.remote.ChatMessageResponseDto
import com.example.medicare.feature.family.domain.model.FamilyChatMessageResponse
import com.google.gson.Gson
import java.time.Instant

internal object ChatMessagePayloadParser {
    fun parseGroup(payload: String, currentUserId: Long?, gson: Gson): ChatMessage? =
        runCatching { gson.fromJson(payload, ChatMessageResponseDto::class.java) }
            .getOrNull()
            ?.takeIf { it.id > 0L && it.text.isNotBlank() && it.user.userId > 0L }
            ?.let { message ->
                ChatMessage(
                    id = message.id.toString(),
                    text = message.text,
                    isMe = message.user.userId == currentUserId,
                    senderName = message.user.name ?: "Thành viên",
                    senderId = message.user.userId,
                    senderRole = message.user.role,
                    timestamp = message.createdAt.toEpochMillisOrNow(),
                )
            }

    fun parseFamily(payload: String, currentUserId: Long?, gson: Gson): ChatMessage? =
        runCatching { gson.fromJson(payload, FamilyChatMessageResponse::class.java) }
            .getOrNull()
            ?.takeIf { it.id > 0L && it.text.isNotBlank() && it.user.id > 0L }
            ?.let { message ->
                ChatMessage(
                    id = message.id.toString(),
                    text = message.text,
                    isMe = message.user.id == currentUserId,
                    senderName = message.user.name,
                    senderId = message.user.id,
                    senderRole = "MEMBER",
                    replyPreview = null,
                    timestamp = message.createdAt.toEpochMillisOrNow(),
                )
            }

    private fun String?.toEpochMillisOrNow(): Long {
        if (this.isNullOrBlank()) return System.currentTimeMillis()
        return runCatching { Instant.parse(this).toEpochMilli() }
            .getOrDefault(System.currentTimeMillis())
    }
}