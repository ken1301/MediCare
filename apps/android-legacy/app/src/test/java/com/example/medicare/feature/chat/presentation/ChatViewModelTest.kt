package com.example.medicare.feature.chat.presentation

import com.example.medicare.core.data.network.NetworkStateProvider
import com.example.medicare.feature.chat.data.repository.ChatDataSource
import com.example.medicare.feature.chat.data.repository.ChatRepositoryEvent
import com.example.medicare.feature.chat.domain.model.ChatGroupPreview
import com.example.medicare.feature.chat.domain.model.ChatMessage
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModelTest {
    @Test
    fun invalidGroupId_failsClosedWithoutRepositoryCalls() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeChatDataSource()
            val viewModel = ChatViewModel(0L, repository, ioDispatcher = dispatcher)

            runCurrent()

            assertEquals(false, viewModel.uiState.value.isLoading)
            assertEquals(false, viewModel.uiState.value.canRetry)
            assertEquals("Không thể mở phòng trò chuyện: dữ liệu nhóm không hợp lệ.", viewModel.uiState.value.error)
            assertEquals(0, repository.historyCalls)
            assertEquals(0, repository.previewCalls)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun retryInitialLoad_ignoresStaleHistoryResponse() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val staleGate = CompletableDeferred<List<ChatMessage>>()
            val repository = FakeChatDataSource().apply {
                historyHandler = { call ->
                    if (call == 1) staleGate.await() else listOf(message("fresh"))
                }
            }
            val viewModel = ChatViewModel(7L, repository, ioDispatcher = dispatcher)

            runCurrent()
            viewModel.retryInitialLoad()
            runCurrent()

            assertEquals(listOf("fresh"), viewModel.uiState.value.messages.map { it.text })
            staleGate.complete(listOf(message("stale")))
            advanceUntilIdle()

            assertEquals(listOf("fresh"), viewModel.uiState.value.messages.map { it.text })
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun retryInitialLoad_ignoresStalePreviewResponse() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val staleGate = CompletableDeferred<ChatGroupPreview>()
            val repository = FakeChatDataSource().apply {
                previewHandler = { call ->
                    if (call == 1) staleGate.await() else preview(20)
                }
            }
            val viewModel = ChatViewModel(7L, repository, ioDispatcher = dispatcher)

            runCurrent()
            viewModel.retryInitialLoad()
            runCurrent()

            assertEquals(20L, viewModel.uiState.value.memberCount)
            staleGate.complete(preview(10))
            advanceUntilIdle()

            assertEquals(20L, viewModel.uiState.value.memberCount)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun asyncSocketFailure_restoresInputAndRemovesOptimisticMessage() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            var socketError: ((Throwable) -> Unit)? = null
            val repository = FakeChatDataSource().apply {
                emitConnected = true
                sendOverSocketHandler = { _, _, onError ->
                    socketError = onError
                    true
                }
            }
            val viewModel = ChatViewModel(7L, repository, ioDispatcher = dispatcher)

            runCurrent()
            viewModel.onInputChange("hello")
            viewModel.sendMessage()
            runCurrent()

            assertFalse(viewModel.uiState.value.isSending)
            assertEquals(listOf("hello"), viewModel.uiState.value.messages.map { it.text })
            socketError!!.invoke(IllegalStateException("socket failed"))
            advanceUntilIdle()

            assertFalse(viewModel.uiState.value.isSending)
            assertEquals("hello", viewModel.uiState.value.inputText)
            assertEquals(emptyList<String>(), viewModel.uiState.value.messages.map { it.text })
            assertTrue(viewModel.uiState.value.error.orEmpty().contains("giữ lại"))
            assertEquals(0, repository.restCalls)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun incomingMessages_replaceOnlyOneMatchingOptimisticMessage() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeChatDataSource().apply {
                emitConnected = true
                sendOverSocketHandler = { _, _, _ -> true }
            }
            val viewModel = ChatViewModel(7L, repository, ioDispatcher = dispatcher)

            runCurrent()
            viewModel.onInputChange("same message")
            viewModel.sendMessage()
            advanceUntilIdle()
            viewModel.onInputChange("same message")
            viewModel.sendMessage()
            advanceUntilIdle()

            repository.emit(
                ChatRepositoryEvent.MessageReceived(
                    ChatMessage(
                        id = "server-1",
                        text = "same message",
                        isMe = true,
                        senderName = "Me",
                        timestamp = 1L,
                    )
                )
            )

            assertEquals(2, viewModel.uiState.value.messages.size)
            assertEquals("server-1", viewModel.uiState.value.messages.first().id)
            assertTrue(viewModel.uiState.value.messages[1].id.startsWith("local-"))

            repository.emit(
                ChatRepositoryEvent.MessageReceived(
                    ChatMessage(
                        id = "server-1",
                        text = "same message",
                        isMe = true,
                        senderName = "Me",
                        timestamp = 1L,
                    )
                )
            )

            assertEquals(2, viewModel.uiState.value.messages.size)
            assertTrue(viewModel.uiState.value.messages[1].id.startsWith("local-"))

            repository.emit(
                ChatRepositoryEvent.MessageReceived(
                    ChatMessage(
                        id = "server-2",
                        text = "same message",
                        isMe = false,
                        senderName = "Member",
                        timestamp = 2L,
                    )
                )
            )

            assertEquals(3, viewModel.uiState.value.messages.size)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun staleSocketFailure_doesNotOverwriteNewerSend() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            var socketCalls = 0
            var staleError: ((Throwable) -> Unit)? = null
            val repository = FakeChatDataSource().apply {
                emitConnected = true
                sendOverSocketHandler = { _, _, onError ->
                    if (socketCalls++ == 0) {
                        staleError = onError
                        onError(IllegalStateException("stale socket failure"))
                    }
                    true
                }
            }
            val viewModel = ChatViewModel(7L, repository, ioDispatcher = dispatcher)

            runCurrent()
            viewModel.onInputChange("first")
            viewModel.sendMessage()
            runCurrent()
            viewModel.onInputChange("second")
            viewModel.sendMessage()
            runCurrent()

            staleError!!.invoke(IllegalStateException("late stale socket failure"))
            assertEquals(listOf("second"), viewModel.uiState.value.messages.map { it.text })
            assertEquals("", viewModel.uiState.value.inputText)
            assertEquals(null, viewModel.uiState.value.error)
            advanceUntilIdle()
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun moderationActions_rejectInvalidIdsAndBlankReasonsWithoutRepositoryCalls() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeChatDataSource()
            val viewModel = ChatViewModel(7L, repository, ioDispatcher = dispatcher)
            runCurrent()
            val errors = mutableListOf<String>()

            viewModel.kickMember(0L, "reason", onSuccess = {}, onError = errors::add)
            viewModel.kickMember(8L, "   ", onSuccess = {}, onError = errors::add)
            viewModel.reportMessage(0L, "reason", onSuccess = {}, onError = errors::add)
            viewModel.reportMessage(9L, "   ", onSuccess = {}, onError = errors::add)

            assertEquals(
                listOf(
                    "Thành viên không hợp lệ",
                    "Lý do mời thành viên rời nhóm không được để trống",
                    "Tin nhắn không hợp lệ",
                    "Lý do báo cáo không được để trống"
                ),
                errors
            )
            assertEquals(0, repository.kickCalls)
            assertEquals(0, repository.reportCalls)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun restFallback_marksTypedSuccessStateWithoutParsingMessageCopy() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeChatDataSource()
            val viewModel = ChatViewModel(7L, repository, ioDispatcher = dispatcher)

            runCurrent()
            viewModel.onInputChange("hello")
            viewModel.sendMessage()
            advanceUntilIdle()

            assertTrue(viewModel.uiState.value.isFallbackSuccess)
            assertTrue(viewModel.uiState.value.error?.isNotBlank() == true)
            assertEquals(1, repository.restCalls)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun disconnectEvent_usesTypedRetryingFlagInsteadOfMessageCopy() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeChatDataSource()
            val networkState = TestNetworkStateProvider()
            val viewModel = ChatViewModel(
                7L,
                repository,
                networkStateProvider = networkState,
                ioDispatcher = dispatcher,
            )

            runCurrent()
            networkState.online.value = false
            runCurrent()
            repository.emit(ChatRepositoryEvent.Disconnected("custom retry text", retrying = true))
            assertEquals("custom retry text", viewModel.uiState.value.connectionStatusHint)
            assertEquals(null, viewModel.uiState.value.error)

            repository.emit(ChatRepositoryEvent.Disconnected("terminal text", retrying = false))
            assertEquals(null, viewModel.uiState.value.connectionStatusHint)
            assertEquals("terminal text", viewModel.uiState.value.error)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun moderationActions_areSingleFlightPerTargetAndReleaseAfterCompletion() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val kickGate = CompletableDeferred<Unit>()
            val repository = FakeChatDataSource().apply {
                kickHandler = { kickGate.await() }
            }
            val viewModel = ChatViewModel(7L, repository, ioDispatcher = dispatcher)
            runCurrent()
            val errors = mutableListOf<String>()
            var successes = 0

            viewModel.kickMember(8L, "reason", onSuccess = { successes++ }, onError = errors::add)
            runCurrent()
            viewModel.kickMember(8L, "reason", onSuccess = { successes++ }, onError = errors::add)

            assertEquals(1, repository.kickCalls)
            assertEquals(listOf("Thao tác đang được xử lý"), errors)

            kickGate.complete(Unit)
            advanceUntilIdle()
            assertEquals(1, successes)

            viewModel.kickMember(8L, "reason", onSuccess = { successes++ }, onError = errors::add)
            runCurrent()
            assertEquals(2, repository.kickCalls)
        } finally {
            Dispatchers.resetMain()
        }
    }

    private fun message(text: String) = ChatMessage(
        id = text,
        text = text,
        isMe = false,
        senderName = "Member",
        timestamp = 0L,
    )

    private fun preview(memberCount: Long) = ChatGroupPreview(
        id = 7L,
        name = "Group",
        memberCount = memberCount,
    )
}

private class TestNetworkStateProvider : NetworkStateProvider {
    val online = MutableStateFlow(true)
    override val isOnline: StateFlow<Boolean> = online
}

private class FakeChatDataSource : ChatDataSource {
    var historyCalls = 0
    var previewCalls = 0
    var kickCalls = 0
    var reportCalls = 0
    var restCalls = 0
    var emitConnected = false
    var sendOverSocketHandler: ((Long, String, (Throwable) -> Unit) -> Boolean)? = null
    var kickHandler: suspend () -> Unit = {}
    var historyHandler: suspend (Int) -> List<ChatMessage> = { emptyList() }
    var previewHandler: suspend (Int) -> ChatGroupPreview = { ChatGroupPreview(id = it.toLong(), name = "Group") }
    var eventListener: ((ChatRepositoryEvent) -> Unit)? = null

    override suspend fun loadHistory(groupId: Long): List<ChatMessage> = historyHandler(++historyCalls)

    override suspend fun loadGroupPreview(groupId: Long): ChatGroupPreview = previewHandler(++previewCalls)

    override suspend fun sendViaRest(groupId: Long, content: String): ChatMessage {
        restCalls++
        return ChatMessage(id = content, text = content, isMe = true, senderName = "Me", timestamp = 0L)
    }

    override fun connect(groupId: Long, onEvent: (ChatRepositoryEvent) -> Unit) {
        eventListener = onEvent
        if (emitConnected) onEvent(ChatRepositoryEvent.Connected)
    }

    fun emit(event: ChatRepositoryEvent) {
        eventListener?.invoke(event)
    }

    override fun sendOverSocket(groupId: Long, content: String, onError: (Throwable) -> Unit): Boolean =
        sendOverSocketHandler?.invoke(groupId, content, onError) ?: false

    override fun disconnect() = Unit

    override suspend fun leaveGroup(groupId: Long) = Unit

    override suspend fun kickMember(groupId: Long, userId: Long, reason: String) {
        kickCalls++
        kickHandler()
    }

    override suspend fun reportMessage(messageId: Long, reason: String) { reportCalls++ }
}
