package com.example.medicare.feature.chat.presentation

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
import org.junit.Assert.assertEquals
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

private class FakeChatDataSource : ChatDataSource {
    var historyCalls = 0
    var previewCalls = 0
    var kickCalls = 0
    var reportCalls = 0
    var historyHandler: suspend (Int) -> List<ChatMessage> = { emptyList() }
    var previewHandler: suspend (Int) -> ChatGroupPreview = { ChatGroupPreview(id = it.toLong(), name = "Group") }

    override suspend fun loadHistory(groupId: Long): List<ChatMessage> = historyHandler(++historyCalls)

    override suspend fun loadGroupPreview(groupId: Long): ChatGroupPreview = previewHandler(++previewCalls)

    override suspend fun sendViaRest(groupId: Long, content: String): ChatMessage = ChatMessage(id = content, text = content, isMe = true, senderName = "Me", timestamp = 0L)

    override fun connect(groupId: Long, onEvent: (ChatRepositoryEvent) -> Unit) = Unit

    override fun sendOverSocket(groupId: Long, content: String, onError: (Throwable) -> Unit): Boolean = false

    override fun disconnect() = Unit

    override suspend fun leaveGroup(groupId: Long) = Unit

    override suspend fun kickMember(groupId: Long, userId: Long, reason: String) { kickCalls++ }

    override suspend fun reportMessage(messageId: Long, reason: String) { reportCalls++ }
}
