package com.example.medicare.feature.booking.data.remote

import android.util.Log
import com.example.medicare.core.data.storage.SecureSessionManager
import io.reactivex.disposables.CompositeDisposable
import org.json.JSONObject
import ua.naiksoftware.stomp.Stomp
import ua.naiksoftware.stomp.StompClient
import ua.naiksoftware.stomp.dto.LifecycleEvent
import ua.naiksoftware.stomp.dto.StompHeader
import com.example.medicare.feature.booking.domain.port.ConsultationSocketGateway

sealed interface ConsultationSocketEvent {
    data object Connected : ConsultationSocketEvent
    data class Disconnected(val message: String) : ConsultationSocketEvent
    data class MessageReceived(val payload: String) : ConsultationSocketEvent
    data class ErrorReceived(
        val threadId: Long,
        val code: String,
        val message: String,
        val retryable: Boolean,
    ) : ConsultationSocketEvent
}

class ConsultationWebSocketClient(
    private val secureSessionManager: SecureSessionManager,
    private val webSocketUrl: String = com.example.medicare.AppConfig.WEBSOCKET_URL
) : ConsultationSocketGateway {
    private val disposables = CompositeDisposable()
    private var stompClient: StompClient? = null
    private var subscribedThreadId: Long? = null

    override fun connect(threadId: Long, onEvent: (ConsultationSocketEvent) -> Unit) {
        disconnect()
        val client = Stomp.over(Stomp.ConnectionProvider.OKHTTP, webSocketUrl)
        stompClient = client
        subscribedThreadId = null

        disposables.add(
            client.lifecycle().subscribe({ event ->
                when (event.type) {
                    LifecycleEvent.Type.OPENED -> {
                        Log.d("ConsultationChat", "WebSocket connected for thread=$threadId")
                        subscribeToTopic(client, threadId, onEvent)
                        onEvent(ConsultationSocketEvent.Connected)
                    }

                    LifecycleEvent.Type.ERROR -> {
                        Log.e("ConsultationChat", "WebSocket error", event.exception)
                        onEvent(
                            ConsultationSocketEvent.Disconnected(
                                event.exception?.localizedMessage ?: "Mất kết nối phòng tư vấn"
                            )
                        )
                    }

                    LifecycleEvent.Type.CLOSED -> {
                        Log.w("ConsultationChat", "WebSocket closed for thread=$threadId")
                        onEvent(ConsultationSocketEvent.Disconnected("Đang kết nối lại..."))
                    }

                    else -> Unit
                }
            }, { error ->
                Log.e("ConsultationChat", "Lifecycle subscription error", error)
                onEvent(ConsultationSocketEvent.Disconnected(error.localizedMessage ?: "Mất kết nối phòng tư vấn"))
            })
        )

        client.connect(headers())
    }

    override fun send(threadId: Long, payload: String, onError: (Throwable) -> Unit): Boolean {
        val client = stompClient ?: return false
        disposables.add(
            client.send("/app/consultation/thread/$threadId", payload).subscribe({}, onError)
        )
        return true
    }

    override fun disconnect() {
        disposables.clear()
        subscribedThreadId = null
        stompClient?.disconnect()
        stompClient = null
    }

    private fun subscribeToTopic(
        client: StompClient,
        threadId: Long,
        onEvent: (ConsultationSocketEvent) -> Unit,
    ) {
        if (subscribedThreadId == threadId) return
        subscribedThreadId = threadId
        disposables.add(
            client.topic("/topic/consultation/thread/$threadId").subscribe({ message ->
                onEvent(ConsultationSocketEvent.MessageReceived(message.payload))
            }, { error ->
                Log.e("ConsultationChat", "Topic subscription error", error)
                onEvent(ConsultationSocketEvent.Disconnected(error.localizedMessage ?: "Không thể kết nối phòng tư vấn"))
            })
        )
        disposables.add(
            client.topic("/user/queue/consultation-errors").subscribe({ message ->
                parseError(message.payload, threadId)?.let(onEvent)
            }, { error ->
                Log.e("ConsultationChat", "Error queue subscription failed", error)
            })
        )
    }

    private fun parseError(payload: String, activeThreadId: Long): ConsultationSocketEvent.ErrorReceived? {
        return runCatching {
            val json = JSONObject(payload)
            val threadId = json.optLong("threadId", -1L)
            val code = json.optString("code").takeIf { it.isNotBlank() } ?: return@runCatching null
            val message = json.optString("message").takeIf { it.isNotBlank() }
                ?: "Không thể gửi tin nhắn. Vui lòng thử lại sau."
            if (threadId != activeThreadId) return@runCatching null
            ConsultationSocketEvent.ErrorReceived(
                threadId = threadId,
                code = code,
                message = message,
                retryable = json.optBoolean("retryable", false),
            )
        }.getOrNull()
    }

    private fun headers(): List<StompHeader> {
        val token = secureSessionManager.getAccessToken()
        return if (!token.isNullOrBlank()) {
            listOf(StompHeader("Authorization", "Bearer $token"))
        } else {
            emptyList()
        }
    }
}
