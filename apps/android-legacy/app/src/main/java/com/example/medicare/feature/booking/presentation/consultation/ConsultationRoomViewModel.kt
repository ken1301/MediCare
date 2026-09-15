package com.example.medicare.feature.booking.presentation.consultation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.medicare.core.data.network.AlwaysOnlineNetworkStateProvider
import com.example.medicare.core.data.network.NetworkStateProvider
import com.example.medicare.core.data.network.userMessage
import com.example.medicare.feature.booking.data.remote.ConsultationSocketEvent
import com.example.medicare.feature.booking.domain.model.ConsultationMessage
import com.example.medicare.feature.booking.domain.model.ConsultationThreadResponse
import com.example.medicare.feature.booking.domain.model.SendConsultationMessageRequest
import com.example.medicare.feature.booking.domain.port.BookingDataSource
import com.example.medicare.feature.booking.domain.port.ConsultationSocketGateway
import com.google.gson.Gson
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

private const val INVALID_BOOKING_ID_MESSAGE = "Yêu cầu đặt lịch không hợp lệ"
private const val INVALID_CONSULTATION_THREAD_MESSAGE = "Dữ liệu phòng tư vấn không hợp lệ"

data class ConsultationRoomState(
    val isLoading: Boolean = true,
    val error: String? = null,
    val thread: ConsultationThreadResponse? = null,
    val messages: List<ConsultationMessage> = emptyList(),
    val isConnected: Boolean = false,
    val isActionLoading: Boolean = false,
    val actionSuccess: String? = null
)

class ConsultationRoomViewModel(
    private val repository: BookingDataSource,
    private val webSocketClient: ConsultationSocketGateway,
    private val gson: Gson = Gson(),
    private val networkStateProvider: NetworkStateProvider = AlwaysOnlineNetworkStateProvider()
) : ViewModel() {

    private val _state = MutableStateFlow(ConsultationRoomState())
    val state: StateFlow<ConsultationRoomState> = _state.asStateFlow()

    private var reconnectJob: Job? = null
    private var reconnectAttempt = 0
    private val sessionGeneration = AtomicLong(0L)
    private val messageLoadToken = AtomicLong(0L)
    private val actionInFlight = AtomicBoolean(false)

    companion object {
        private const val MAX_RECONNECT_ATTEMPTS = 5
        private const val BASE_RECONNECT_DELAY_MS = 1_000L
    }

    init {
        viewModelScope.launch {
            networkStateProvider.isOnline.collect { online ->
                if (!online) {
                    _state.update { it.copy(isConnected = false) }
                } else {
                    val threadId = _state.value.thread?.id
                    if (threadId != null && !_state.value.isConnected) {
                        reconnectJob?.cancel()
                        reconnectJob = null
                        reconnectAttempt = 0
                        connectWebSocket(threadId, sessionGeneration.get())
                    }
                }
            }
        }
    }

    fun loadRoom(bookingId: Long) {
        if (bookingId <= 0L) {
            sessionGeneration.incrementAndGet()
            messageLoadToken.incrementAndGet()
            reconnectJob?.cancel()
            reconnectJob = null
            reconnectAttempt = 0
            webSocketClient.disconnect()
            _state.value = ConsultationRoomState(
                isLoading = false,
                error = INVALID_BOOKING_ID_MESSAGE
            )
            return
        }
        val generation = sessionGeneration.incrementAndGet()
        messageLoadToken.incrementAndGet()
        reconnectJob?.cancel()
        reconnectJob = null
        reconnectAttempt = 0
        webSocketClient.disconnect()
        _state.update {
            it.copy(
                isLoading = true,
                error = null,
                thread = null,
                messages = emptyList(),
                isConnected = false,
                isActionLoading = false,
                actionSuccess = null
            )
        }
        viewModelScope.launch {
            val result = repository.provisionConsultationThread(bookingId)
            result.onSuccess { thread ->
                if (sessionGeneration.get() != generation) return@onSuccess
                if (thread.id <= 0L) {
                    _state.update { it.copy(isLoading = false, error = INVALID_CONSULTATION_THREAD_MESSAGE) }
                    return@onSuccess
                }
                _state.update { it.copy(thread = thread) }
                loadMessages(thread.id, generation)
                connectWebSocket(thread.id, generation)
            }.onFailure { e ->
                if (sessionGeneration.get() != generation) return@onFailure
                _state.update { it.copy(isLoading = false, error = e.userMessage("Lỗi khi vào phòng tư vấn")) }
            }
        }
    }

    fun retryMessages() {
        val threadId = _state.value.thread?.id ?: return
        loadMessages(threadId, sessionGeneration.get())
    }

    private fun loadMessages(threadId: Long, generation: Long) {
        val requestToken = messageLoadToken.incrementAndGet()
        viewModelScope.launch {
            val result = repository.getConsultationMessages(threadId)
            if (sessionGeneration.get() != generation || messageLoadToken.get() != requestToken) return@launch
            result.onSuccess { messages ->
                if (sessionGeneration.get() != generation || messageLoadToken.get() != requestToken) return@onSuccess
                _state.update { current ->
                    if (current.thread?.id != threadId) current
                    else current.copy(isLoading = false, messages = messages, error = null)
                }
            }.onFailure { e ->
                if (sessionGeneration.get() != generation || messageLoadToken.get() != requestToken) return@onFailure
                _state.update { current ->
                    if (current.thread?.id != threadId) current
                    else current.copy(isLoading = false, error = e.userMessage("Lỗi khi tải tin nhắn"))
                }
            }
        }
    }

    private fun connectWebSocket(threadId: Long, generation: Long) {
        if (sessionGeneration.get() != generation || _state.value.thread?.id != threadId) return
        webSocketClient.connect(threadId) event@{ event ->
            if (sessionGeneration.get() != generation || _state.value.thread?.id != threadId) return@event
            when (event) {
                is ConsultationSocketEvent.Connected -> {
                    reconnectAttempt = 0
                    reconnectJob?.cancel()
                    reconnectJob = null
                    _state.update { current ->
                        if (current.thread?.id != threadId) current else current.copy(isConnected = true, error = null)
                    }
                }

                is ConsultationSocketEvent.Disconnected -> {
                    _state.update { current ->
                        if (current.thread?.id != threadId) current else current.copy(
                            isConnected = false,
                            error = com.example.medicare.core.data.network.safeUserMessage(
                                event.message,
                                "Mất kết nối phòng tư vấn"
                            )
                        )
                    }
                    scheduleReconnect(threadId, generation)
                }

                is ConsultationSocketEvent.ErrorReceived -> {
                    if (event.threadId == threadId) {
                        _state.update { current ->
                            if (current.thread?.id != threadId) current else current.copy(
                                error = com.example.medicare.core.data.network.safeUserMessage(
                                    event.message,
                                    "Không thể gửi tin nhắn. Vui lòng thử lại sau."
                                )
                            )
                        }
                    }
                }

                is ConsultationSocketEvent.MessageReceived -> {
                    try {
                        val newMessage = gson.fromJson(event.payload, ConsultationMessage::class.java)
                        _state.update { current ->
                            if (current.thread?.id != threadId || sessionGeneration.get() != generation) {
                                current
                            } else {
                                val newList = current.messages.toMutableList()
                                if (newList.none { msg -> msg.id == newMessage.id }) {
                                    newList.add(newMessage)
                                }
                                current.copy(messages = newList)
                            }
                        }
                    } catch (_: Exception) {
                    }
                }
            }
        }
    }

    private fun scheduleReconnect(threadId: Long, generation: Long) {
        if (!networkStateProvider.isOnline.value) return
        if (reconnectJob?.isActive == true || reconnectAttempt >= MAX_RECONNECT_ATTEMPTS) {
            return
        }

        reconnectAttempt++
        val delayMs = BASE_RECONNECT_DELAY_MS * (1L shl (reconnectAttempt - 1))
        reconnectJob = viewModelScope.launch {
            delay(delayMs)
            if (sessionGeneration.get() == generation && _state.value.thread?.id == threadId && !_state.value.isConnected) {
                connectWebSocket(threadId, generation)
            }
        }
    }

    fun sendMessage(content: String): Boolean {
        val threadId = _state.value.thread?.id ?: return false
        val normalized = content.trim()
        if (normalized.isBlank()) {
            _state.update { it.copy(error = "Nội dung tin nhắn không được để trống") }
            return false
        }
        if (!_state.value.isConnected) {
            _state.update { it.copy(error = "Phòng tư vấn đang mất kết nối, vui lòng thử lại sau") }
            return false
        }
        val generation = sessionGeneration.get()
        val request = SendConsultationMessageRequest(content = normalized)
        val payload = gson.toJson(request)
        val queued = webSocketClient.send(threadId, payload) error@{ error ->
            if (sessionGeneration.get() == generation && _state.value.thread?.id == threadId) {
                _state.update { it.copy(error = error.userMessage("Không thể gửi tin nhắn")) }
            }
        }
        if (!queued) {
            _state.update { it.copy(error = "Phòng tư vấn chưa sẵn sàng để gửi tin nhắn") }
        }
        return queued
    }

    fun completeConsultation(bookingId: Long, onDone: () -> Unit) {
        if (bookingId <= 0L) {
            _state.update { it.copy(error = INVALID_BOOKING_ID_MESSAGE) }
            return
        }
        if (!actionInFlight.compareAndSet(false, true)) return
        val generation = sessionGeneration.get()
        viewModelScope.launch {
            _state.update { it.copy(isActionLoading = true, error = null) }
            try {
                val result = repository.completeConsultation(bookingId)
                result.onSuccess { updated ->
                    if (sessionGeneration.get() != generation) return@onSuccess
                    _state.update {
                        it.copy(
                            thread = it.thread?.copy(status = updated.status),
                            isActionLoading = false,
                            actionSuccess = "Phiên tư vấn đã kết thúc."
                        )
                    }
                    onDone()
                }.onFailure { e ->
                    if (sessionGeneration.get() != generation) return@onFailure
                    _state.update { it.copy(isActionLoading = false, error = e.userMessage("Không thể kết thúc phiên tư vấn")) }
                }
            } catch (e: Exception) {
                if (sessionGeneration.get() == generation) {
                    _state.update { it.copy(isActionLoading = false, error = e.userMessage("Không thể kết thúc phiên tư vấn")) }
                }
            } finally {
                actionInFlight.set(false)
                if (sessionGeneration.get() == generation) {
                    _state.update { it.copy(isActionLoading = false) }
                }
            }
        }
    }

    fun restrictMessaging(bookingId: Long) {
        if (bookingId <= 0L) {
            _state.update { it.copy(error = INVALID_BOOKING_ID_MESSAGE) }
            return
        }
        if (!actionInFlight.compareAndSet(false, true)) return
        val generation = sessionGeneration.get()
        viewModelScope.launch {
            _state.update { it.copy(isActionLoading = true, error = null) }
            try {
                val result = repository.restrictMessaging(bookingId)
                result.onSuccess { updated ->
                    if (sessionGeneration.get() != generation) return@onSuccess
                    _state.update {
                        it.copy(
                            thread = it.thread?.copy(status = updated.status),
                            isActionLoading = false,
                            actionSuccess = "Đã hạn chế nhắn tin trong phiên này."
                        )
                    }
                }.onFailure { e ->
                    if (sessionGeneration.get() != generation) return@onFailure
                    _state.update { it.copy(isActionLoading = false, error = e.userMessage("Không thể hạn chế nhắn tin")) }
                }
            } catch (e: Exception) {
                if (sessionGeneration.get() == generation) {
                    _state.update { it.copy(isActionLoading = false, error = e.userMessage("Không thể hạn chế nhắn tin")) }
                }
            } finally {
                actionInFlight.set(false)
                if (sessionGeneration.get() == generation) {
                    _state.update { it.copy(isActionLoading = false) }
                }
            }
        }
    }

    fun unrestrictMessaging(bookingId: Long) {
        if (bookingId <= 0L) {
            _state.update { it.copy(error = INVALID_BOOKING_ID_MESSAGE) }
            return
        }
        if (!actionInFlight.compareAndSet(false, true)) return
        val generation = sessionGeneration.get()
        viewModelScope.launch {
            _state.update { it.copy(isActionLoading = true, error = null) }
            try {
                val result = repository.unrestrictMessaging(bookingId)
                result.onSuccess { updated ->
                    if (sessionGeneration.get() != generation) return@onSuccess
                    _state.update {
                        it.copy(
                            thread = it.thread?.copy(status = updated.status),
                            isActionLoading = false,
                            actionSuccess = "Đã hủy hạn chế nhắn tin thành công."
                        )
                    }
                }.onFailure { e ->
                    if (sessionGeneration.get() != generation) return@onFailure
                    _state.update { it.copy(isActionLoading = false, error = e.userMessage("Không thể hủy hạn chế nhắn tin")) }
                }
            } catch (e: Exception) {
                if (sessionGeneration.get() == generation) {
                    _state.update { it.copy(isActionLoading = false, error = e.userMessage("Không thể hủy hạn chế nhắn tin")) }
                }
            } finally {
                actionInFlight.set(false)
                if (sessionGeneration.get() == generation) {
                    _state.update { it.copy(isActionLoading = false) }
                }
            }
        }
    }

    fun clearActionSuccess() {
        _state.update { it.copy(actionSuccess = null) }
    }

    fun clearError() {
        _state.update { it.copy(error = null) }
    }

    override fun onCleared() {
        sessionGeneration.incrementAndGet()
        messageLoadToken.incrementAndGet()
        reconnectJob?.cancel()
        super.onCleared()
        webSocketClient.disconnect()
    }
}

class ConsultationRoomViewModelFactory(
    private val repository: BookingDataSource,
    private val webSocketClient: ConsultationSocketGateway,
    private val networkStateProvider: NetworkStateProvider = AlwaysOnlineNetworkStateProvider()
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(ConsultationRoomViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return ConsultationRoomViewModel(repository, webSocketClient, networkStateProvider = networkStateProvider) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
