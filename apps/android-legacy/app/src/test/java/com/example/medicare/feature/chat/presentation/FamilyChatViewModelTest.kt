package com.example.medicare.feature.chat.presentation

import com.example.medicare.core.data.network.NetworkStateProvider
import com.example.medicare.feature.chat.data.repository.ChatRepositoryEvent
import com.example.medicare.feature.chat.data.repository.FamilyChatDataSource
import com.example.medicare.feature.chat.domain.model.ChatMessage
import com.example.medicare.feature.family.domain.model.FamilyChatMessageResponse
import com.example.medicare.feature.family.domain.model.FamilyChatPageResponse
import com.example.medicare.feature.family.domain.model.FamilyChatUserDto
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
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FamilyChatViewModelTest {
    @Test
    fun switchingFamily_ignoresStaleHistoryResponse() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val staleGate = CompletableDeferred<FamilyChatPageResponse>()
            val api = FakeFamilyChatDataSource().apply {
                historyHandler = { familyId, _, _ ->
                    if (historyCalls == 1) staleGate.await()
                    else pageFor(familyId, "current family")
                }
            }
            val viewModel = FamilyChatViewModel(api, ioDispatcher = dispatcher)

            viewModel.bindFamily(101L)
            runCurrent()
            viewModel.bindFamily(202L)
            runCurrent()

            assertEquals(202L, viewModel.uiState.value.activeFamilyId)
            assertEquals(listOf("current family"), viewModel.uiState.value.messages.map { it.text })

            staleGate.complete(pageFor(101L, "stale family"))
            advanceUntilIdle()

            assertEquals(202L, viewModel.uiState.value.activeFamilyId)
            assertEquals(listOf("current family"), viewModel.uiState.value.messages.map { it.text })
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun unbind_ignoresHistoryResponseFromDisposedFamily() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val staleGate = CompletableDeferred<FamilyChatPageResponse>()
            val api = FakeFamilyChatDataSource().apply {
                historyHandler = { _, _, _ -> staleGate.await() }
            }
            val viewModel = FamilyChatViewModel(api, ioDispatcher = dispatcher)

            viewModel.bindFamily(303L)
            runCurrent()
            viewModel.unbind()
            runCurrent()
            staleGate.complete(pageFor(303L, "disposed family"))
            advanceUntilIdle()

            assertTrue(viewModel.uiState.value.messages.isEmpty())
            assertTrue(viewModel.uiState.value.error == null)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun staleSendError_doesNotOverwriteNewerFamilyMessage() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            var sendCalls = 0
            var staleError: ((Throwable) -> Unit)? = null
            val api = FakeFamilyChatDataSource().apply {
                emitConnected = true
                sendHandler = { _, _, onError ->
                    if (sendCalls++ == 0) staleError = onError
                    true
                }
            }
            val viewModel = FamilyChatViewModel(api, ioDispatcher = dispatcher)

            viewModel.bindFamily(404L)
            runCurrent()
            viewModel.onInputChange("first")
            viewModel.sendMessage()
            runCurrent()
            viewModel.onInputChange("second")
            viewModel.sendMessage()
            runCurrent()

            staleError!!.invoke(IllegalStateException("late send failure"))
            assertEquals(listOf("second", "first"), viewModel.uiState.value.messages.map { it.text })
            assertEquals("", viewModel.uiState.value.inputText)
            assertEquals(null, viewModel.uiState.value.error)
            advanceUntilIdle()
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun incomingMessages_replaceOnlyOneMatchingOptimisticFamilyMessage() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val api = FakeFamilyChatDataSource().apply {
                emitConnected = true
                sendHandler = { _, _, _ -> true }
            }
            val viewModel = FamilyChatViewModel(api, ioDispatcher = dispatcher)

            viewModel.bindFamily(606L)
            runCurrent()
            viewModel.onInputChange("same family message")
            viewModel.sendMessage()
            runCurrent()
            viewModel.onInputChange("same family message")
            viewModel.sendMessage()
            runCurrent()

            api.emit(
                ChatRepositoryEvent.MessageReceived(
                    ChatMessage(
                        id = "server-family-1",
                        text = "same family message",
                        isMe = true,
                        senderName = "Me",
                        timestamp = 1L,
                    )
                )
            )

            assertEquals(2, viewModel.uiState.value.messages.size)
            assertEquals("server-family-1", viewModel.uiState.value.messages.first().id)
            assertTrue(viewModel.uiState.value.messages[1].id.startsWith("local-"))

            api.emit(
                ChatRepositoryEvent.MessageReceived(
                    ChatMessage(
                        id = "server-family-1",
                        text = "same family message",
                        isMe = true,
                        senderName = "Me",
                        timestamp = 1L,
                    )
                )
            )

            assertEquals(2, viewModel.uiState.value.messages.size)
            assertTrue(viewModel.uiState.value.messages[1].id.startsWith("local-"))

            api.emit(
                ChatRepositoryEvent.MessageReceived(
                    ChatMessage(
                        id = "server-family-2",
                        text = "same family message",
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
    fun disconnectEvent_separatesRetryHintFromTerminalError() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val api = FakeFamilyChatDataSource()
            val networkState = TestFamilyNetworkStateProvider()
            val viewModel = FamilyChatViewModel(
                api,
                networkStateProvider = networkState,
                ioDispatcher = dispatcher,
            )

            viewModel.bindFamily(505L)
            runCurrent()
            networkState.online.value = false
            runCurrent()

            api.emit(ChatRepositoryEvent.Disconnected("custom retry text", retrying = true))
            assertEquals("custom retry text", viewModel.uiState.value.connectionHint)
            assertEquals(null, viewModel.uiState.value.error)

            api.emit(ChatRepositoryEvent.Disconnected("terminal text", retrying = false))
            assertEquals(null, viewModel.uiState.value.connectionHint)
            assertEquals("terminal text", viewModel.uiState.value.error)
        } finally {
            Dispatchers.resetMain()
        }
    }

    private fun pageFor(familyId: Long, text: String) = FamilyChatPageResponse(
        content = listOf(
            FamilyChatMessageResponse(
                id = familyId,
                text = text,
                createdAt = "2026-09-05T00:00:00Z",
                user = FamilyChatUserDto(id = 1L, name = "Member"),
            )
        ),
        page = 0,
        size = 20,
        totalElements = 1L,
        totalPages = 1,
        last = true,
    )
}

private class TestFamilyNetworkStateProvider : NetworkStateProvider {
    val online = MutableStateFlow(true)
    override val isOnline: StateFlow<Boolean> = online
}

private class FakeFamilyChatDataSource : FamilyChatDataSource {
    var historyCalls = 0
    var emitConnected = false
    var sendHandler: ((Long, String, (Throwable) -> Unit) -> Boolean)? = null
    var historyHandler: (suspend (Long, Int, Int) -> FamilyChatPageResponse)? = null
    var eventListener: ((ChatRepositoryEvent) -> Unit)? = null

    override suspend fun loadHistory(familyId: Long, page: Int, size: Int): FamilyChatPageResponse {
        historyCalls += 1
        return historyHandler?.invoke(familyId, page, size) ?: FamilyChatPageResponse()
    }

    override fun mapToChatMessages(pageResponse: FamilyChatPageResponse): List<ChatMessage> =
        pageResponse.content.map {
            ChatMessage(id = it.id.toString(), text = it.text, isMe = false, senderName = it.user.name, timestamp = 0L)
        }

    override fun connect(familyId: Long, onEvent: (ChatRepositoryEvent) -> Unit) {
        eventListener = onEvent
        if (emitConnected) onEvent(ChatRepositoryEvent.Connected)
    }

    fun emit(event: ChatRepositoryEvent) {
        eventListener?.invoke(event)
    }

    override fun send(familyId: Long, content: String, onError: (Throwable) -> Unit): Boolean =
        sendHandler?.invoke(familyId, content, onError) ?: false

    override fun disconnect() = Unit
}
