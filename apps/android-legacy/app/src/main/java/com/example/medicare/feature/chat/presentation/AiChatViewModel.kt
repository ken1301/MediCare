package com.example.medicare.feature.chat.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.medicare.core.data.network.errorMessage
import com.example.medicare.feature.chat.data.remote.AiChatApi
import com.example.medicare.feature.chat.data.remote.AiChatRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID
import kotlinx.coroutines.launch

private const val MAX_AI_MESSAGE_LENGTH = 4000

data class AiMessage(
    val text: String,
    val isUser: Boolean,
    val isLoading: Boolean = false,
    val retryText: String? = null,
    val retryKey: String? = null
)

class AiChatViewModel(
    private val aiChatApi: AiChatApi
) : ViewModel() {
    private val _messages = MutableStateFlow(
        listOf(
            AiMessage(
                text = "Xin chào! Tôi là MediCare AI, trợ lý sức khỏe gia đình.\n\n" +
                    "Tôi có thể giúp bạn tóm tắt thông tin sức khỏe, gợi ý câu hỏi cần hỏi bác sĩ và nhắc kiểm tra thông tin thuốc.\n\n" +
                    "Lưu ý: AI chỉ hỗ trợ tham khảo, không thay thế chẩn đoán hoặc tư vấn y tế trực tiếp.",
                isUser = false
            )
        )
    )
    val messages: StateFlow<List<AiMessage>> = _messages.asStateFlow()

    private val _isTyping = MutableStateFlow(false)
    val isTyping = _isTyping.asStateFlow()

    private var conversationId: Long? = null

    fun sendMessage(text: String, consentGiven: Boolean = false) {
        val trimmed = text.trim()
        if (trimmed.isBlank() || _isTyping.value) return

        if (trimmed.length > MAX_AI_MESSAGE_LENGTH) {
            _messages.value = _messages.value + AiMessage(
                "Tin nhắn không được vượt quá $MAX_AI_MESSAGE_LENGTH ký tự.",
                isUser = false
            )
            return
        }

        if (!consentGiven) {
            _messages.value = _messages.value + AiMessage(
                "Bạn cần đồng ý cho phép xử lý dữ liệu y tế trước khi gửi tin nhắn cho AI.",
                isUser = false
            )
            return
        }

        val idempotencyKey = UUID.randomUUID().toString()
        _messages.value = _messages.value + AiMessage(trimmed, isUser = true)
        requestMessage(trimmed, consentGiven, idempotencyKey)
    }

    fun retryMessage(
        text: String,
        consentGiven: Boolean,
        idempotencyKey: String? = null
    ) {
        val trimmed = text.trim()
        if (trimmed.isBlank() || _isTyping.value) return

        if (!consentGiven) {
            _messages.value = _messages.value + AiMessage(
                "Bạn cần đồng ý cho phép xử lý dữ liệu y tế trước khi thử lại tin nhắn.",
                isUser = false
            )
            return
        }

        val retryIndex = _messages.value.indexOfLast {
            it.retryText == trimmed && (idempotencyKey == null || it.retryKey == idempotencyKey)
        }
        if (retryIndex < 0) return

        val retryKey = _messages.value[retryIndex].retryKey
            ?: idempotencyKey
            ?: UUID.randomUUID().toString()
        _messages.value = _messages.value.toMutableList().also { it.removeAt(retryIndex) }
        requestMessage(trimmed, consentGiven, retryKey)
    }

    private fun requestMessage(
        trimmed: String,
        consentGiven: Boolean,
        idempotencyKey: String
    ) {
        _isTyping.value = true

        viewModelScope.launch {
            try {
                val response = aiChatApi.chatWithAi(
                    request = AiChatRequest(
                        message = trimmed,
                        conversationId = conversationId,
                        consentGiven = consentGiven
                    ),
                    idempotencyKey = idempotencyKey
                )
                if (response.isSuccessful) {
                    val envelope = response.body()
                    val reply = envelope?.data?.reply
                        ?: envelope?.message
                        ?: "Máy chủ AI không trả về nội dung."
                    conversationId = envelope?.data?.conversationId ?: conversationId
                    _messages.value = _messages.value + AiMessage(reply, isUser = false)
                } else {
                    _messages.value = _messages.value + AiMessage(
                        response.errorMessage("Hệ thống AI đang gặp sự cố."),
                        isUser = false,
                        retryText = trimmed,
                        retryKey = idempotencyKey
                    )
                }
            } catch (e: Exception) {
                _messages.value = _messages.value + AiMessage(
                    "Không thể kết nối đến máy chủ AI. Vui lòng thử lại sau.",
                    isUser = false,
                    retryText = trimmed,
                    retryKey = idempotencyKey
                )
            } finally {
                _isTyping.value = false
            }
        }
    }
}

class AiChatViewModelFactory(
    private val aiChatApi: AiChatApi
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(AiChatViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return AiChatViewModel(aiChatApi) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
