package com.example.medicare.feature.chat.data.repository

import com.example.medicare.core.data.network.errorMessage
import com.example.medicare.core.data.network.requireData

import com.example.medicare.core.data.storage.SecureSessionManager
import com.example.medicare.feature.chat.data.remote.ChatSocketEvent
import com.example.medicare.feature.chat.data.remote.FamilyChatWebSocketClient
import com.example.medicare.feature.chat.domain.model.ChatMessage
import com.example.medicare.feature.family.data.remote.FamilyApi
import com.example.medicare.feature.family.domain.model.FamilyChatPageResponse
import com.google.gson.Gson

interface FamilyChatDataSource {
    suspend fun loadHistory(familyId: Long, page: Int = 0, size: Int = 20): FamilyChatPageResponse
    fun mapToChatMessages(pageResponse: FamilyChatPageResponse): List<ChatMessage>
    fun connect(familyId: Long, onEvent: (ChatRepositoryEvent) -> Unit)
    fun send(familyId: Long, content: String, onError: (Throwable) -> Unit): Boolean
    fun disconnect()
}
class FamilyChatRepository(
    private val api: FamilyApi,
    private val webSocketClient: FamilyChatWebSocketClient,
    private val secureSessionManager: SecureSessionManager,
    private val gson: Gson = Gson()
) : FamilyChatDataSource {
    override suspend fun loadHistory(familyId: Long, page: Int, size: Int): FamilyChatPageResponse {
        val response = api.getChatHistory(familyId, page, size)
        if (!response.isSuccessful) {
            throw IllegalStateException(response.errorMessage("Không thể tải lịch sử tin nhắn gia đình"))
        }
        return response.requireData(
            fallback = "Không thể tải lịch sử tin nhắn gia đình",
            missingDataMessage = "Không nhận được phản hồi từ server"
        )
    }

    override fun mapToChatMessages(pageResponse: FamilyChatPageResponse): List<ChatMessage> {
        val currentUserId = secureSessionManager.getUserId()
        return pageResponse.content.mapNotNull { ChatMessagePayloadParser.mapFamily(it, currentUserId) }
    }

    override fun connect(familyId: Long, onEvent: (ChatRepositoryEvent) -> Unit) {
        webSocketClient.connect(familyId) { event ->
            when (event) {
                ChatSocketEvent.Connected -> onEvent(ChatRepositoryEvent.Connected)
                is ChatSocketEvent.Disconnected -> {
                    onEvent(ChatRepositoryEvent.Disconnected(event.message, event.retrying))
                }
                is ChatSocketEvent.MessageReceived -> {
                    ChatMessagePayloadParser
                        .parseFamily(event.payload, secureSessionManager.getUserId(), gson)
                        ?.let { onEvent(ChatRepositoryEvent.MessageReceived(it)) }
                }
            }
        }
    }

    override fun send(familyId: Long, content: String, onError: (Throwable) -> Unit): Boolean {
        val payloadMap = mapOf(
            "familyId" to familyId,
            "content" to content
        )
        val jsonPayload = gson.toJson(payloadMap)
        return webSocketClient.send(jsonPayload, onError)
    }

    override fun disconnect() = webSocketClient.disconnect()

}
