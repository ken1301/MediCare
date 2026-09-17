package com.example.medicare.feature.chat.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.medicare.core.data.network.AlwaysOnlineNetworkStateProvider
import com.example.medicare.core.data.network.NetworkStateProvider
import com.example.medicare.core.data.network.userMessage
import com.example.medicare.feature.chat.data.repository.ChatDataSource
import com.example.medicare.feature.chat.data.repository.ChatRepositoryEvent
import com.example.medicare.feature.chat.domain.model.ChatMessage
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

data class ChatUiState(
    val isLoading: Boolean = true,
    val memberCount: Long? = null,
    val myRole: String? = null,
    val messages: List<ChatMessage> = emptyList(),
    val inputText: String = "",
    val isConnected: Boolean = false,
    val error: String? = null,
    val connectionStatusHint: String? = null,
    val isFallbackSuccess: Boolean = false,
    val slowCountdown: Int = 0,
    val isSending: Boolean = false,
    val canRetry: Boolean = true,
)

class ChatViewModel(
    private val groupId: Long,
    private val repository: ChatDataSource,
    private val networkStateProvider: NetworkStateProvider = AlwaysOnlineNetworkStateProvider(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {
    private var reconnectJob: Job? = null
    private var countdownJob: Job? = null
    private val pendingMutationKeys = ConcurrentHashMap.newKeySet<String>()
    private var reconnectAttempt = 0
    private val _uiState = MutableStateFlow(ChatUiState())
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()
    private val historyLoadToken = AtomicLong(0)
    private val previewLoadToken = AtomicLong(0)
    private val connectionGeneration = AtomicLong(0)
    private val sendRequestToken = AtomicLong(0)

    init {
        if (groupId <= 0L) {
            _uiState.update {
                it.copy(
                    isLoading = false,
                    error = "Không thể mở phòng trò chuyện: dữ liệu nhóm không hợp lệ.",
                    canRetry = false,
                )
            }
        } else {
            viewModelScope.launch {
                networkStateProvider.isOnline.drop(1).collect { online ->
                    if (!online) {
                        _uiState.update { it.copy(isConnected = false, isFallbackSuccess = false, connectionStatusHint = "Mất kết nối mạng") }
                    } else if (!_uiState.value.isConnected) {
                        reconnectJob?.cancel()
                        reconnectJob = null
                        reconnectAttempt = 0
                        connect()
                    }
                }
            }
            retryInitialLoad()
        }
    }
    fun onInputChange(value: String) = _uiState.update { it.copy(inputText = value) }

    fun retryInitialLoad() {
        if (groupId <= 0L) return
        reconnectJob?.cancel()
        reconnectJob = null
        reconnectAttempt = 0
        loadGroupPreview()
        loadHistory()
        if (networkStateProvider.isOnline.value) connect()
        else _uiState.update { it.copy(isConnected = false, isFallbackSuccess = false, connectionStatusHint = "Mất kết nối mạng") }
    }

    fun sendMessage() {
        val content = _uiState.value.inputText.trim()
        if (content.isBlank() || _uiState.value.slowCountdown > 0 || _uiState.value.isSending) return

        val socketReady = _uiState.value.isConnected
        val requestToken = sendRequestToken.incrementAndGet()
        _uiState.update { it.copy(inputText = "", isSending = true, error = null, isFallbackSuccess = false) }

        viewModelScope.launch {
            if (socketReady) {
                sendWithSocket(content, connectionGeneration.get(), requestToken)
            } else {
                sendWithRestFallback(content, "Đã lưu tin nhắn. Realtime đang kết nối lại.", requestToken)
            }
        }
    }

    private suspend fun sendWithSocket(content: String, sendGeneration: Long, requestToken: Long) {
        val optimistic = ChatMessage(
            id = "local-${java.util.UUID.randomUUID()}",
            text = content,
            isMe = true,
            senderName = "Tôi",
            timestamp = System.currentTimeMillis(),
        )
        val socketFailure = AtomicBoolean(false)

        val sent = withContext(ioDispatcher) {
            repository.sendOverSocket(groupId, content) {
                socketFailure.set(true)
                if (sendRequestToken.get() != requestToken) return@sendOverSocket
                _uiState.update { current ->
                        current.copy(
                            isSending = false,
                            isFallbackSuccess = false,
                            inputText = content,
                            messages = current.messages.filterNot { it.id == optimistic.id },
                            error = "Không thể gửi realtime. Nội dung được giữ lại, hãy thử lại qua kết nối dự phòng.",
                        )
                    }
            }
        }

        if (sent && !socketFailure.get() && sendRequestToken.get() == requestToken && connectionGeneration.get() == sendGeneration) {
            _uiState.update {
                it.copy(
                    isSending = false,
                    isFallbackSuccess = false,
                    messages = listOf(optimistic) + it.messages,
                    error = null,
                )
            }
            startSlowMode()
        } else if (!sent) {
            sendWithRestFallback(content, "Đã lưu qua kết nối dự phòng.", requestToken)
        } else if (!socketFailure.get() && sendRequestToken.get() == requestToken) {
            _uiState.update {
                it.copy(
                    isSending = false,
                    isFallbackSuccess = false,
                    inputText = content,
                    error = "Kết nối realtime đã thay đổi. Nội dung được giữ lại, hãy thử lại.",
                )
            }
        }
    }

    private suspend fun sendWithRestFallback(content: String, successMessage: String, requestToken: Long) {
        runCatching {
            withContext(ioDispatcher) {
                repository.sendViaRest(groupId, content)
            }
        }.onSuccess { saved ->
            if (sendRequestToken.get() != requestToken) return@onSuccess
            _uiState.update { current ->
                val updatedMessages = if (current.messages.any { it.id == saved.id }) {
                    current.messages
                } else {
                    listOf(saved) + current.messages
                }
                current.copy(
                    isSending = false,
                    isFallbackSuccess = true,
                    messages = updatedMessages,
                    error = successMessage,
                )
            }
            startSlowMode()
            reconnect()
        }.onFailure { error ->
            if (sendRequestToken.get() != requestToken) return@onFailure
            _uiState.update {
                it.copy(
                    isSending = false,
                    isFallbackSuccess = false,
                    inputText = content,
                    error = error.userMessage("Không thể gửi tin nhắn. Vui lòng thử lại."),
                )
            }
        }
    }

    private fun loadHistory() {
        val requestToken = historyLoadToken.incrementAndGet()
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null, isFallbackSuccess = false) }
            runCatching {
                withContext(ioDispatcher) {
                    repository.loadHistory(groupId)
                }
            }.onSuccess { messages ->
                if (historyLoadToken.get() != requestToken) return@onSuccess
                _uiState.update { it.copy(isLoading = false, messages = messages) }
            }.onFailure { error ->
                if (historyLoadToken.get() != requestToken) return@onFailure
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isFallbackSuccess = false,
                        error = error.userMessage("Không thể tải lịch sử tin nhắn"),
                    )
                }
            }
        }
    }

    private fun loadGroupPreview() {
        val requestToken = previewLoadToken.incrementAndGet()
        viewModelScope.launch {
            runCatching {
                withContext(ioDispatcher) {
                    repository.loadGroupPreview(groupId)
                }
            }.onSuccess { preview ->
                if (previewLoadToken.get() != requestToken) return@onSuccess
                _uiState.update { it.copy(memberCount = preview.memberCount, myRole = preview.myRole) }
            }
        }
    }

    private fun connect() {
        val generation = connectionGeneration.incrementAndGet()
        viewModelScope.launch(ioDispatcher) {
            repository.connect(groupId) { event ->
                if (connectionGeneration.get() != generation) return@connect
                when (event) {
                    ChatRepositoryEvent.Connected -> {
                        reconnectAttempt = 0
                        _uiState.update { it.copy(isConnected = true, isFallbackSuccess = false, error = null) }
                    }

                    is ChatRepositoryEvent.Disconnected -> {
                        val message = event.message
                        if (event.retrying) {
                            _uiState.update {
                                it.copy(
                                    isConnected = false,
                                    connectionStatusHint = message,
                                )
                            }
                        } else {
                            _uiState.update {
                                it.copy(
                                    isConnected = false,
                                    error = message,
                                    connectionStatusHint = null,
                                )
                            }
                        }
                        reconnect()
                    }

                    is ChatRepositoryEvent.MessageReceived -> {
                        _uiState.update { current ->
                            if (current.messages.any { it.id == event.message.id }) {
                                current
                            } else {
                                val optimisticIndex = if (event.message.isMe) {
                                    current.messages.indexOfFirst {
                                        it.isMe && it.text == event.message.text && it.id.startsWith("local-")
                                    }
                                } else {
                                    -1
                                }
                                val withoutOptimistic = if (optimisticIndex >= 0) {
                                    current.messages.filterIndexed { index, _ -> index != optimisticIndex }
                                } else {
                                    current.messages
                                }
                                current.copy(messages = listOf(event.message) + withoutOptimistic)
                            }
                        }
                    }
                }
            }
        }
    }

    private fun reconnect() {
        if (!networkStateProvider.isOnline.value) return
        if (reconnectJob?.isActive == true) return
        if (reconnectAttempt >= 5) {
            _uiState.update {
                it.copy(
                    isConnected = false,
                    connectionStatusHint = null,
                    error = "Không thể kết nối lại sau nhiều lần thử. Vui lòng kiểm tra mạng."
                )
            }
            return
        }
        reconnectAttempt++
        reconnectJob = viewModelScope.launch {
            delay(2000L * reconnectAttempt)
            connect()
        }
    }

    private fun startSlowMode() {
        countdownJob?.cancel()
        countdownJob = viewModelScope.launch {
            for (remaining in 5 downTo 1) {
                _uiState.update { it.copy(slowCountdown = remaining) }
                delay(1000)
            }
            _uiState.update { it.copy(slowCountdown = 0) }
        }
    }

    fun leaveGroup(onSuccess: () -> Unit, onError: (String) -> Unit) {
        if (groupId <= 0L) {
            onError("Phòng trò chuyện không hợp lệ")
            return
        }
        if (!claimMutation("leave-group", onError)) return
        viewModelScope.launch {
            try {
                withContext(ioDispatcher) {
                    repository.leaveGroup(groupId)
                }
                onSuccess()
            } catch (error: Throwable) {
                onError(error.userMessage("Không thể rời nhóm"))
            } finally {
                releaseMutation("leave-group")
            }
        }
    }

    fun kickMember(userId: Long, reason: String, onSuccess: () -> Unit, onError: (String) -> Unit) {
        if (groupId <= 0L) {
            onError("Phòng trò chuyện không hợp lệ")
            return
        }
        if (userId <= 0L) {
            onError("Thành viên không hợp lệ")
            return
        }
        if (reason.isBlank()) {
            onError("Lý do mời thành viên rời nhóm không được để trống")
            return
        }
        val mutationKey = "kick:$userId"
        if (!claimMutation(mutationKey, onError)) return
        viewModelScope.launch {
            try {
                withContext(ioDispatcher) {
                    repository.kickMember(groupId, userId, reason.trim())
                }
                onSuccess()
            } catch (error: Throwable) {
                onError(error.userMessage("Không thể mời thành viên rời nhóm"))
            } finally {
                releaseMutation(mutationKey)
            }
        }
    }

    fun reportMessage(messageId: Long, reason: String, onSuccess: () -> Unit, onError: (String) -> Unit) {
        if (groupId <= 0L) {
            onError("Phòng trò chuyện không hợp lệ")
            return
        }
        if (messageId <= 0L) {
            onError("Tin nhắn không hợp lệ")
            return
        }
        if (reason.isBlank()) {
            onError("Lý do báo cáo không được để trống")
            return
        }
        val mutationKey = "report:$messageId"
        if (!claimMutation(mutationKey, onError)) return
        viewModelScope.launch {
            try {
                withContext(ioDispatcher) {
                    repository.reportMessage(messageId, reason.trim())
                }
                onSuccess()
            } catch (error: Throwable) {
                onError(error.userMessage("Không thể báo cáo tin nhắn"))
            } finally {
                releaseMutation(mutationKey)
            }
        }
    }

    private fun claimMutation(key: String, onError: (String) -> Unit): Boolean {
        if (pendingMutationKeys.add(key)) return true
        onError("Thao tác đang được xử lý")
        return false
    }

    private fun releaseMutation(key: String) {
        pendingMutationKeys.remove(key)
    }

    override fun onCleared() {
        historyLoadToken.incrementAndGet()
        previewLoadToken.incrementAndGet()
        connectionGeneration.incrementAndGet()
        sendRequestToken.incrementAndGet()
        countdownJob?.cancel()
        reconnectJob?.cancel()
        repository.disconnect()
        super.onCleared()
    }
}

class ChatViewModelFactory(
    private val groupId: Long,
    private val repository: ChatDataSource,
    private val networkStateProvider: NetworkStateProvider = AlwaysOnlineNetworkStateProvider(),
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(ChatViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return ChatViewModel(groupId, repository, networkStateProvider) as T
        }
        throw IllegalArgumentException("Không tìm thấy ViewModel phù hợp")
    }
}
