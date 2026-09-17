package com.example.medicare.feature.chat.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.medicare.core.data.network.AlwaysOnlineNetworkStateProvider
import com.example.medicare.core.data.network.NetworkStateProvider
import com.example.medicare.feature.chat.data.repository.ChatRepositoryEvent
import com.example.medicare.feature.chat.data.repository.FamilyChatDataSource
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
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicLong

data class FamilyChatUiState(
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val messages: List<ChatMessage> = emptyList(),
    val inputText: String = "",
    val isConnected: Boolean = false,
    val connectionHint: String? = null,
    val error: String? = null,
    val hasMore: Boolean = false,
    val currentPage: Int = 0,
    val activeFamilyId: Long? = null,
    val isSending: Boolean = false,
)

class FamilyChatViewModel(
    private val repository: FamilyChatDataSource,
    private val networkStateProvider: NetworkStateProvider = AlwaysOnlineNetworkStateProvider(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {
    private val _uiState = MutableStateFlow(FamilyChatUiState())
    val uiState: StateFlow<FamilyChatUiState> = _uiState.asStateFlow()

    @Volatile private var boundFamilyId: Long? = null
    private val sessionGeneration = AtomicLong(0L)
    private val historyLoadToken = AtomicLong(0L)
    private val sendRequestToken = AtomicLong(0L)
    private var reconnectJob: Job? = null
    private var reconnectAttempt = 0
    private var loadedFamilyId: Long? = null

    companion object {
        private const val MAX_MESSAGE_LENGTH = 2000
    }

    init {
        viewModelScope.launch {
            networkStateProvider.isOnline.drop(1).collect { online ->
                if (!online) {
                    _uiState.update { it.copy(isConnected = false, connectionHint = "Mất kết nối mạng") }
                } else {
                    val familyId = boundFamilyId
                    if (familyId != null && !_uiState.value.isConnected) {
                        reconnectJob?.cancel()
                        reconnectJob = null
                        reconnectAttempt = 0
                        connect(familyId)
                    }
                }
            }
        }
    }

    fun bindFamily(familyId: Long) {
        if (boundFamilyId == familyId && loadedFamilyId == familyId) {
            reconnectAttempt = 0
            loadHistory(familyId, page = 0)
            if (!_uiState.value.isConnected && networkStateProvider.isOnline.value) connect(familyId)
            return
        }

        sessionGeneration.incrementAndGet()
        sendRequestToken.incrementAndGet()
        historyLoadToken.incrementAndGet()
        disconnect()
        reconnectAttempt = 0
        boundFamilyId = familyId
        _uiState.value = FamilyChatUiState(
            isLoading = true,
            activeFamilyId = familyId,
        )
        loadHistory(familyId, page = 0)
        if (networkStateProvider.isOnline.value) connect(familyId)
        else _uiState.update { it.copy(connectionHint = "Mất kết nối mạng") }
    }

    fun retry() {
        val familyId = boundFamilyId ?: return
        loadHistory(familyId, page = 0)
        if (!_uiState.value.isConnected) {
            connect(familyId)
        }
    }

    fun unbind() {
        sessionGeneration.incrementAndGet()
        sendRequestToken.incrementAndGet()
        historyLoadToken.incrementAndGet()
        boundFamilyId = null
        loadedFamilyId = null
        disconnect()
        reconnectJob?.cancel()
        reconnectJob = null

        _uiState.update {
            it.copy(
                isConnected = false,
                connectionHint = null,
                isSending = false,
            )
        }
    }

    fun onInputChange(value: String) {
        val normalized = value.take(MAX_MESSAGE_LENGTH)
        _uiState.update {
            it.copy(
                inputText = normalized,
                error = if (value.length > MAX_MESSAGE_LENGTH) {
                    "Tin nhắn không được vượt quá $MAX_MESSAGE_LENGTH ký tự"
                } else {
                    null
                }
            )
        }
    }

    fun sendMessage() {
        val familyId = boundFamilyId ?: return
        val generation = sessionGeneration.get()
        val requestToken = sendRequestToken.incrementAndGet()
        val content = _uiState.value.inputText.trim()
        if (content.isBlank() || _uiState.value.isSending) return

        if (!_uiState.value.isConnected) {
            _uiState.update {
                it.copy(error = "Đang mất kết nối phòng chat gia đình. Vui lòng thử lại sau.")
            }
            return
        }

        _uiState.update { it.copy(inputText = "", isSending = true, error = null) }
        val optimistic = ChatMessage(
            id = "local-${java.util.UUID.randomUUID()}",
            text = content,
            isMe = true,
            senderName = "Tôi",
            timestamp = System.currentTimeMillis(),
        )
        _uiState.update { it.copy(messages = listOf(optimistic) + it.messages) }

        val sent = repository.send(familyId, content) error@{ _ ->
            if (!isCurrentFamily(familyId, generation) || sendRequestToken.get() != requestToken) return@error
            _uiState.update { current ->
                current.copy(
                    isSending = false,
                    messages = current.messages.filterNot { it.id == optimistic.id },
                    inputText = content,
                    error = "Không thể gửi tin nhắn gia đình. Vui lòng thử lại.",
                )
            }
        }

        if (!isCurrentFamily(familyId, generation) || sendRequestToken.get() != requestToken) return
        if (sent) {
            _uiState.update { it.copy(isSending = false, error = null) }
        } else {
            _uiState.update { current ->
                current.copy(
                    isSending = false,
                    messages = current.messages.filterNot { it.id == optimistic.id },
                    inputText = content,
                    error = "Không thể gửi tin nhắn gia đình. Vui lòng thử lại.",
                )
            }
        }
    }

    fun loadMore() {
        val familyId = boundFamilyId ?: return
        val state = _uiState.value
        if (!state.hasMore || state.isLoading || state.isLoadingMore) return
        loadHistory(familyId, page = state.currentPage + 1)
    }

    private fun loadHistory(familyId: Long, page: Int) {
        val requestToken = historyLoadToken.incrementAndGet()
        val generation = sessionGeneration.get()
        viewModelScope.launch {
            if (!isCurrentFamily(familyId, generation)) return@launch
            if (page == 0) {
                _uiState.update { it.copy(isLoading = true, error = null) }
            } else {
                _uiState.update { it.copy(isLoadingMore = true, error = null) }
            }

            runCatching {
                withContext(ioDispatcher) { repository.loadHistory(familyId, page = page) }
            }.onSuccess { response ->
                if (!isCurrentFamily(familyId, generation) || historyLoadToken.get() != requestToken) return@onSuccess
                val mapped = repository.mapToChatMessages(response)
                _uiState.update { current ->
                    current.copy(
                        isLoading = false,
                        isLoadingMore = false,
                        messages = if (page == 0) mapped else current.messages + mapped,
                        hasMore = !response.last,
                        currentPage = response.page,
                        error = null,
                    )
                }
                if (page == 0 && isCurrentFamily(familyId, generation)) {
                    loadedFamilyId = familyId
                }
            }.onFailure {
                if (!isCurrentFamily(familyId, generation) || historyLoadToken.get() != requestToken) return@onFailure
                _uiState.update { current ->
                    current.copy(
                        isLoading = false,
                        isLoadingMore = false,
                        error = "Không thể tải lịch sử trò chuyện gia đình.",
                    )
                }
            }
        }
    }

    private fun isCurrentFamily(familyId: Long, generation: Long): Boolean =
        boundFamilyId == familyId && sessionGeneration.get() == generation

    private fun connect(familyId: Long) {
        val generation = sessionGeneration.get()
        repository.connect(familyId) event@{ event ->
            if (!isCurrentFamily(familyId, generation)) return@event
            when (event) {
                ChatRepositoryEvent.Connected -> {
                    reconnectAttempt = 0
                    reconnectJob?.cancel()
                    _uiState.update {
                        it.copy(
                            isConnected = true,
                            connectionHint = "Đang trò chuyện cùng gia đình",
                            error = null,
                        )
                    }
                }

                is ChatRepositoryEvent.Disconnected -> {
                    _uiState.update {
                        if (event.retrying) {
                            it.copy(
                                isConnected = false,
                                connectionHint = event.message,
                                error = null,
                            )
                        } else {
                            it.copy(
                                isConnected = false,
                                connectionHint = null,
                                error = event.message,
                            )
                        }
                    }
                    reconnect(familyId)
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

    private fun reconnect(familyId: Long) {
        if (!networkStateProvider.isOnline.value) return
        if (reconnectJob?.isActive == true) return
        if (reconnectAttempt >= 5) {
            _uiState.update {
                it.copy(
                    isConnected = false,
                    connectionHint = null,
                    error = "Không thể kết nối lại gia đình sau nhiều lần thử."
                )
            }
            return
        }
        reconnectAttempt++
        reconnectJob = viewModelScope.launch {
            delay(2000L * reconnectAttempt)
            if (boundFamilyId == familyId) {
                connect(familyId)
            }
        }
    }

    private fun disconnect() {
        repository.disconnect()
        reconnectJob?.cancel()
    }

    override fun onCleared() {
        sessionGeneration.incrementAndGet()
        sendRequestToken.incrementAndGet()
        disconnect()
        super.onCleared()
    }
}

class FamilyChatViewModelFactory(
    private val repository: FamilyChatDataSource,
    private val networkStateProvider: NetworkStateProvider = AlwaysOnlineNetworkStateProvider(),
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(FamilyChatViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return FamilyChatViewModel(repository, networkStateProvider) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
