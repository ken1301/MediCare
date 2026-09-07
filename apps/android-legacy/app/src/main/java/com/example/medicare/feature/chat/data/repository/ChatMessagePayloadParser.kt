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
            ?.let { mapGroup(it, currentUserId) }

    fun mapGroup(message: ChatMessageResponseDto, currentUserId: Long?): ChatMessage? =
        runCatching {
            message.takeIf { it.id > 0L && it.text.isNotBlank() && it.user.userId > 0L }
                ?.let {
                    ChatMessage(
                        id = it.id.toString(),
                        text = it.text,
                        isMe = it.user.userId == currentUserId,
                        senderName = it.user.name ?: "Thành viên",
                        senderId = it.user.userId,
                        senderRole = it.user.role,
                        timestamp = it.createdAt.toEpochMillisOrNow(),
                    )
                }
        }.getOrNull()

    fun parseFamily(payload: String, currentUserId: Long?, gson: Gson): ChatMessage? =
        runCatching { gson.fromJson(payload, FamilyChatMessageResponse::class.java) }
            .getOrNull()
            ?.let { mapFamily(it, currentUserId) }

    fun mapFamily(message: FamilyChatMessageResponse, currentUserId: Long?): ChatMessage? =
        runCatching {
            message.takeIf { it.id > 0L && it.text.isNotBlank() && it.user.id > 0L }
                ?.let {
                    ChatMessage(
                        id = it.id.toString(),
                        text = it.text,
                        isMe = it.user.id == currentUserId,
                        senderName = it.user.name,
                        senderId = it.user.id,
                        senderRole = "MEMBER",
                        replyPreview = null,
                        timestamp = it.createdAt.toEpochMillisOrNow(),
                    )
                }
        }.getOrNull()

    private fun String?.toEpochMillisOrNow(): Long {
        if (this.isNullOrBlank()) return System.currentTimeMillis()
        return runCatching { Instant.parse(this).toEpochMilli() }
            .getOrDefault(System.currentTimeMillis())
    }
}