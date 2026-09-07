package com.example.medicare.feature.notifications.presentation

import com.example.medicare.core.data.network.ApiResponse
import com.example.medicare.core.data.network.PageResponse
import com.example.medicare.feature.notifications.data.remote.NotificationApi
import com.example.medicare.feature.notifications.data.remote.UnreadCountResponse
import com.example.medicare.feature.notifications.domain.model.NotificationItem
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response
import java.io.IOException
import java.util.ArrayDeque

@OptIn(ExperimentalCoroutinesApi::class)
class NotificationsCenterViewModelTest {


    @Test
    fun refresh_ignoresStaleNotificationResponse() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val staleResponse = CompletableDeferred<Response<ApiResponse<PageResponse<NotificationItem>>>>()
            var serveStale = true
            val current = notification(id = 2L, isRead = false, createdAt = "2026-06-18T08:00:00Z")
            val api = FakeNotificationApi().apply {
                getNotificationsHandler = {
                    if (serveStale) staleResponse.await()
                    else successPage(listOf(current))
                }
                unreadCountResponses += successUnreadCount(1)
                unreadCountResponses += successUnreadCount(1)
            }
            val viewModel = NotificationsCenterViewModel(api, dispatcher)

            viewModel.loadNotifications(null)
            runCurrent()
            serveStale = false
            viewModel.loadNotifications(null)
            advanceUntilIdle()

            assertEquals(listOf(2L), viewModel.uiState.value.notifications.map { it.id })

            staleResponse.complete(successPage(listOf(notification(1L, false, "2026-06-17T08:00:00Z"))))
            advanceUntilIdle()

            assertEquals(listOf(2L), viewModel.uiState.value.notifications.map { it.id })
        } finally {
            Dispatchers.resetMain()
        }
    }
    @Test
    fun loadNotifications_fallsBackToDerivedUnreadCountWhenCountRequestFails() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val api = FakeNotificationApi().apply {
                notificationsResponses += successPage(
                    listOf(
                        notification(
                            id = 2L,
                            isRead = false,
                            createdAt = "2026-06-17T10:00:00Z"
                        ),
                        notification(
                            id = 1L,
                            isRead = true,
                            createdAt = "2026-06-16T09:00:00Z"
                        ),
                        notification(
                            id = 3L,
                            isRead = false,
                            createdAt = "2026-06-18T08:00:00Z"
                        )
                    )
                )
                unreadCountResponses += errorUnreadCount("count failed")
            }
            val viewModel = NotificationsCenterViewModel(api, dispatcher)

            viewModel.loadNotifications(null)
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(listOf(3L, 2L, 1L), state.notifications.map { it.id })
            assertEquals(2, state.unreadCount)
            assertNotNull(state.error)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun loadNotifications_filtersNonPositiveIdsBeforeRendering() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val api = FakeNotificationApi().apply {
                notificationsResponses += successPage(
                    listOf(
                        notification(id = 0L, isRead = false, createdAt = "2026-06-18T10:00:00Z"),
                        notification(id = 2L, isRead = false, createdAt = "2026-06-18T09:00:00Z")
                    )
                )
                unreadCountResponses += errorUnreadCount("count failed")
            }
            val viewModel = NotificationsCenterViewModel(api, dispatcher)

            viewModel.loadNotifications(null)
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(listOf(2L), state.notifications.map { it.id })
            assertEquals(1, state.unreadCount)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun loadNotifications_userMessage_masksIOExceptionWithUrlAndResetsLoadingState() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val ioException = IOException("Failed to connect to https://api.medicare.com/v1/notifications")
            val api = FakeNotificationApi().apply {
                getNotificationsThrowable = ioException
            }
            val viewModel = NotificationsCenterViewModel(api, dispatcher)

            viewModel.loadNotifications(null)
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals("Lỗi kết nối mạng", state.error)
            assertFalse(state.isLoading)
            assertFalse(state.isActionLoading)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun loadNotifications_unreadCountThrowable_masksIOExceptionWithUrl() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val first = notification(id = 1L, isRead = false, createdAt = "2026-06-18T08:00:00Z")
            val api = FakeNotificationApi().apply {
                notificationsResponses += successPage(listOf(first))
                unreadCountResponses += Response.success(
                    ApiResponse(
                        success = true,
                        data = null,
                        message = "Failed to fetch count from https://api.medicare.com/v1/unread-count"
                    )
                )
            }
            val viewModel = NotificationsCenterViewModel(api, dispatcher)

            viewModel.loadNotifications(null)
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals("Không thể tải số thông báo chưa đọc", state.error)
            assertEquals(1, state.unreadCount)
            assertFalse(state.isLoading)
        } finally {
            Dispatchers.resetMain()
        }
    }


    @Test
    fun duplicateMarkAsRead_whileFirstRequestIsPending_callsApiOnce() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val first = notification(id = 1L, isRead = false, createdAt = "2026-06-18T08:00:00Z")
            val pendingResponse = CompletableDeferred<Response<ApiResponse<NotificationItem>>>()
            val api = FakeNotificationApi().apply {
                notificationsResponses += successPage(listOf(first))
                unreadCountResponses += successUnreadCount(1)
                unreadCountResponses += successUnreadCount(0)
                markAsReadCompletable = pendingResponse
            }
            val viewModel = NotificationsCenterViewModel(api, dispatcher)

            viewModel.loadNotifications(null)
            advanceUntilIdle()
            viewModel.markAsRead(1L)
            viewModel.markAsRead(1L)
            runCurrent()

            assertEquals(1, api.markAsReadCallCount)

            pendingResponse.complete(successNotification(first.copy(isRead = true)))
            advanceUntilIdle()

            assertEquals(1, api.markAsReadCallCount)
            assertTrue(viewModel.uiState.value.notifications.single().isRead)
        } finally {
            Dispatchers.resetMain()
        }
    }
    @Test
    fun markAsRead_updatesItemAndUsesFallbackUnreadCountWhenRefreshFails() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val first = notification(id = 1L, isRead = false, createdAt = "2026-06-18T08:00:00Z")
            val second = notification(id = 2L, isRead = false, createdAt = "2026-06-17T08:00:00Z")
            val api = FakeNotificationApi().apply {
                notificationsResponses += successPage(listOf(first, second))
                unreadCountResponses += successUnreadCount(2)
                markAsReadResponses.getOrPut(1L) { ArrayDeque() } += successNotification(first.copy(isRead = true))
                unreadCountResponses += errorUnreadCount("refresh failed")
            }
            val viewModel = NotificationsCenterViewModel(api, dispatcher)

            viewModel.loadNotifications(null)
            advanceUntilIdle()
            viewModel.markAsRead(1L)
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertTrue(state.notifications.first { it.id == 1L }.isRead)
            assertFalse(state.notifications.first { it.id == 2L }.isRead)
            assertEquals(1, state.unreadCount)
            assertEquals(null, state.error)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun markAsRead_userMessage_masksIOExceptionWithUrlAndResetsActionLoadingState() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val first = notification(id = 1L, isRead = false, createdAt = "2026-06-18T08:00:00Z")
            val api = FakeNotificationApi().apply {
                notificationsResponses += successPage(listOf(first))
                unreadCountResponses += successUnreadCount(1)
                markAsReadThrowable = IOException("Failed to connect to https://api.medicare.com/v1/notifications/1/read")
            }
            val viewModel = NotificationsCenterViewModel(api, dispatcher)

            viewModel.loadNotifications(null)
            advanceUntilIdle()

            viewModel.markAsRead(1L)
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals("Lỗi kết nối mạng", state.error)
            assertFalse(state.isActionLoading)
            assertFalse(state.isLoading)
        } finally {
            Dispatchers.resetMain()
        }
    }


    @Test
    fun markAsRead_rejectsInvalidOrUnknownNotificationWithoutCallingApi() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val first = notification(id = 1L, isRead = false, createdAt = "2026-06-18T08:00:00Z")
            val api = FakeNotificationApi().apply {
                notificationsResponses += successPage(listOf(first))
                unreadCountResponses += successUnreadCount(1)
            }
            val viewModel = NotificationsCenterViewModel(api, dispatcher)
            viewModel.loadNotifications(null)
            advanceUntilIdle()

            viewModel.markAsRead(0L)
            viewModel.markAsRead(999L)
            advanceUntilIdle()

            assertEquals("Thông báo không hợp lệ", viewModel.uiState.value.error)
            assertEquals(0, api.markAsReadCallCount)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun markAsRead_ignoresStaleResponseAfterRefresh() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val first = notification(id = 1L, isRead = false, createdAt = "2026-06-18T08:00:00Z")
            val refreshed = notification(id = 2L, isRead = false, createdAt = "2026-06-18T09:00:00Z")
            val pendingResponse = CompletableDeferred<Response<ApiResponse<NotificationItem>>>()
            val api = FakeNotificationApi().apply {
                notificationsResponses += successPage(listOf(first))
                unreadCountResponses += successUnreadCount(1)
                markAsReadCompletable = pendingResponse
            }
            val viewModel = NotificationsCenterViewModel(api, dispatcher)
            viewModel.loadNotifications(null)
            advanceUntilIdle()

            viewModel.markAsRead(1L)
            runCurrent()
            api.notificationsResponses += successPage(listOf(refreshed))
            api.unreadCountResponses += successUnreadCount(1)
            viewModel.loadNotifications(null)
            advanceUntilIdle()

            pendingResponse.complete(successNotification(first.copy(isRead = true)))
            advanceUntilIdle()

            assertEquals(listOf(2L), viewModel.uiState.value.notifications.map { it.id })
            assertFalse(viewModel.uiState.value.notifications.single().isRead)
            assertFalse(viewModel.uiState.value.isActionLoading)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun markAllAsRead_ignoresStaleResponseAfterRefresh() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val first = notification(id = 1L, isRead = false, createdAt = "2026-06-18T08:00:00Z")
            val refreshed = notification(id = 2L, isRead = false, createdAt = "2026-06-18T09:00:00Z")
            val pendingResponse = CompletableDeferred<Response<ApiResponse<UnreadCountResponse>>>()
            val api = FakeNotificationApi().apply {
                notificationsResponses += successPage(listOf(first))
                unreadCountResponses += successUnreadCount(1)
                markAllAsReadCompletable = pendingResponse
            }
            val viewModel = NotificationsCenterViewModel(api, dispatcher)
            viewModel.loadNotifications(null)
            advanceUntilIdle()

            viewModel.markAllAsRead()
            runCurrent()
            api.notificationsResponses += successPage(listOf(refreshed))
            api.unreadCountResponses += successUnreadCount(1)
            viewModel.loadNotifications(null)
            advanceUntilIdle()

            pendingResponse.complete(successUnreadCount(0))
            advanceUntilIdle()

            assertEquals(listOf(2L), viewModel.uiState.value.notifications.map { it.id })
            assertFalse(viewModel.uiState.value.notifications.single().isRead)
            assertFalse(viewModel.uiState.value.isActionLoading)
        } finally {
            Dispatchers.resetMain()
        }
    }
    @Test
    fun duplicateMarkAllAsRead_whileFirstRequestIsPending_callsApiOnce() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val first = notification(id = 1L, isRead = false, createdAt = "2026-06-18T08:00:00Z")
            val pendingResponse = CompletableDeferred<Response<ApiResponse<UnreadCountResponse>>>()
            val api = FakeNotificationApi().apply {
                notificationsResponses += successPage(listOf(first))
                unreadCountResponses += successUnreadCount(1)
                markAllAsReadCompletable = pendingResponse
            }
            val viewModel = NotificationsCenterViewModel(api, dispatcher)

            viewModel.loadNotifications(null)
            advanceUntilIdle()
            viewModel.markAllAsRead()
            viewModel.markAllAsRead()
            runCurrent()

            assertEquals(1, api.markAllAsReadCallCount)

            pendingResponse.complete(successUnreadCount(0))
            advanceUntilIdle()

            assertEquals(1, api.markAllAsReadCallCount)
            assertTrue(viewModel.uiState.value.notifications.single().isRead)
        } finally {
            Dispatchers.resetMain()
        }
    }
    @Test
    fun markAllAsRead_restoresPreviousStateWhenRequestFails() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val first = notification(id = 1L, isRead = false, createdAt = "2026-06-18T08:00:00Z")
            val second = notification(id = 2L, isRead = false, createdAt = "2026-06-17T08:00:00Z")
            val api = FakeNotificationApi().apply {
                notificationsResponses += successPage(listOf(first, second))
                unreadCountResponses += successUnreadCount(2)
                markAllResponses += errorUnreadCount("cannot mark all")
            }
            val viewModel = NotificationsCenterViewModel(api, dispatcher)

            viewModel.loadNotifications(null)
            advanceUntilIdle()
            viewModel.markAllAsRead()
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(2, state.unreadCount)
            assertFalse(state.notifications.all { it.isRead })
            assertNotNull(state.error)
            assertFalse(state.isActionLoading)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun markAllAsRead_userMessage_masksIOExceptionWithUrlAndRollsBackState() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val first = notification(id = 1L, isRead = false, createdAt = "2026-06-18T08:00:00Z")
            val api = FakeNotificationApi().apply {
                notificationsResponses += successPage(listOf(first))
                unreadCountResponses += successUnreadCount(1)
                markAllAsReadThrowable = IOException("Failed to connect to https://api.medicare.com/v1/notifications/read-all")
            }
            val viewModel = NotificationsCenterViewModel(api, dispatcher)

            viewModel.loadNotifications(null)
            advanceUntilIdle()

            viewModel.markAllAsRead()
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals("Lỗi kết nối mạng", state.error)
            assertFalse(state.isActionLoading)
            assertFalse(state.isLoading)
            assertEquals(1, state.unreadCount)
            assertFalse(state.notifications.first().isRead)
        } finally {
            Dispatchers.resetMain()
        }
    }

    private fun notification(
        id: Long,
        isRead: Boolean,
        createdAt: String,
    ): NotificationItem {
        return NotificationItem(
            id = id,
            userId = 10L,
            title = "Notification $id",
            message = "Message $id",
            type = "SYSTEM",
            referenceType = null,
            referenceId = null,
            isRead = isRead,
            createdAt = createdAt,
        )
    }

    private fun successPage(items: List<NotificationItem>): Response<ApiResponse<PageResponse<NotificationItem>>> {
        return Response.success(
            ApiResponse(
                success = true,
                data = PageResponse(
                    content = items,
                    page = 0,
                    size = items.size.coerceAtLeast(1),
                    totalElements = items.size.toLong(),
                    totalPages = 1,
                    last = true,
                ),
                message = "ok",
            )
        )
    }

    private fun successNotification(item: NotificationItem): Response<ApiResponse<NotificationItem>> {
        return Response.success(ApiResponse(success = true, data = item, message = "ok"))
    }

    private fun successUnreadCount(count: Long): Response<ApiResponse<UnreadCountResponse>> {
        return Response.success(
            ApiResponse(success = true, data = UnreadCountResponse(count = count), message = "ok")
        )
    }

    private fun errorUnreadCount(message: String): Response<ApiResponse<UnreadCountResponse>> {
        return errorResponse(message)
    }

    private fun <T> errorResponse(message: String, code: Int = 500): Response<ApiResponse<T>> {
        return Response.error(
            code,
            """{"message":"$message"}""".toResponseBody("application/json".toMediaType())
        )
    }
}

private class FakeNotificationApi : NotificationApi {
    val notificationsResponses = ArrayDeque<Response<ApiResponse<PageResponse<NotificationItem>>>>()
    val unreadCountResponses = ArrayDeque<Response<ApiResponse<UnreadCountResponse>>>()
    var getNotificationsHandler: (suspend () -> Response<ApiResponse<PageResponse<NotificationItem>>>)? = null
    val markAllResponses = ArrayDeque<Response<ApiResponse<UnreadCountResponse>>>()
    val markAsReadResponses = mutableMapOf<Long, ArrayDeque<Response<ApiResponse<NotificationItem>>>>()
    var markAllAsReadCompletable: CompletableDeferred<Response<ApiResponse<UnreadCountResponse>>>? = null
    var markAllAsReadCallCount = 0
    var markAsReadCompletable: CompletableDeferred<Response<ApiResponse<NotificationItem>>>? = null
    var markAsReadCallCount = 0

    var getNotificationsThrowable: Throwable? = null
    var getUnreadCountThrowable: Throwable? = null
    var markAllAsReadThrowable: Throwable? = null
    var markAsReadThrowable: Throwable? = null

    override suspend fun getNotifications(
        type: String?,
        page: Int,
        size: Int
    ): Response<ApiResponse<PageResponse<NotificationItem>>> {
        getNotificationsThrowable?.let { throw it }
        getNotificationsHandler?.let { return it() }
        return notificationsResponses.removeFirst()
    }

    override suspend fun markAsRead(id: Long): Response<ApiResponse<NotificationItem>> {
        markAsReadCallCount++
        markAsReadThrowable?.let { throw it }
        markAsReadCompletable?.let { return it.await() }
        return markAsReadResponses[id]?.removeFirst()
            ?: error("Missing markAsRead response for notification $id")
    }

    override suspend fun markAllAsRead(): Response<ApiResponse<UnreadCountResponse>> {
        markAllAsReadCallCount++
        markAllAsReadThrowable?.let { throw it }
        markAllAsReadCompletable?.let { return it.await() }
        return markAllResponses.removeFirst()
    }

    override suspend fun getUnreadCount(): Response<ApiResponse<UnreadCountResponse>> {
        getUnreadCountThrowable?.let { throw it }
        return unreadCountResponses.removeFirst()
    }
}
