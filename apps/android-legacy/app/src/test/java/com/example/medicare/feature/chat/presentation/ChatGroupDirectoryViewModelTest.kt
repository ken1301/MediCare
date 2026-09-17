package com.example.medicare.feature.chat.presentation

import com.example.medicare.core.data.network.ApiResponse
import com.example.medicare.feature.chat.domain.model.ChatGroup
import com.example.medicare.feature.chat.domain.model.ChatGroupPreview
import com.example.medicare.feature.community.data.repository.CommunityRepository
import com.example.medicare.feature.community.domain.model.PageResponse
import com.example.medicare.feature.community.presentation.FakeCommunityApi
import com.example.medicare.feature.community.presentation.FakeMediaApi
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
import retrofit2.Response

@OptIn(ExperimentalCoroutinesApi::class)
class ChatGroupDirectoryViewModelTest {
    @Test
    fun refresh_ignoresStaleMineGroupsResponse() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val staleResponse = CompletableDeferred<Response<ApiResponse<PageResponse<ChatGroup>>>>()
            val freshGroup = ChatGroup(id = 2L, name = "Fresh group")
            val api = FakeCommunityApi().apply {
                myGroupsPageHandler = { _, page, size ->
                    if (page == 0 && myGroupsPageCallCount == 1) staleResponse.await()
                    else Response.success(ApiResponse(true, PageResponse(listOf(freshGroup), page, size, 2, 1, true), "ok"))
                }
            }
            val viewModel = ChatGroupDirectoryViewModel(
                CommunityRepository(api, FakeMediaApi()),
                dispatcher
            )

            viewModel.refresh()
            runCurrent()
            viewModel.refresh()
            runCurrent()

            assertEquals(listOf(freshGroup), viewModel.uiState.value.myGroups)

            staleResponse.complete(Response.success(ApiResponse(true, PageResponse(listOf(ChatGroup(1L, "Stale group")), 0, 30, 1, 1, true), "ok")))
            advanceUntilIdle()

            assertEquals(listOf(freshGroup), viewModel.uiState.value.myGroups)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun loadMoreMine_appendsNextPageWithoutDuplicates() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val first = ChatGroup(id = 1L, name = "First")
            val second = ChatGroup(id = 2L, name = "Second")
            val api = FakeCommunityApi().apply {
                myGroupsPageHandler = { _, page, size ->
                    when (page) {
                        0 -> Response.success(ApiResponse(true, PageResponse(listOf(first), 0, size, 2, 2, false), "ok"))
                        else -> Response.success(ApiResponse(true, PageResponse(listOf(first, second), 1, size, 2, 2, true), "ok"))
                    }
                }
            }
            val viewModel = ChatGroupDirectoryViewModel(CommunityRepository(api, FakeMediaApi()), dispatcher)

            viewModel.refresh()
            advanceUntilIdle()
            viewModel.loadMoreMine()
            advanceUntilIdle()

            assertEquals(listOf(first, second), viewModel.uiState.value.myGroups)
            assertEquals(1, viewModel.uiState.value.myGroupsPage)
            assertEquals(true, viewModel.uiState.value.myGroupsLastPage)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun duplicateJoin_whilePending_callsApiOnce() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val joinResponse = CompletableDeferred<Response<ApiResponse<ChatGroupPreview>>>()
            val api = FakeCommunityApi().apply {
                joinHandler = { joinResponse.await() }
            }
            val viewModel = ChatGroupDirectoryViewModel(
                CommunityRepository(api, FakeMediaApi()),
                dispatcher
            )
            val group = ChatGroup(id = 7L, name = "Heart health")

            viewModel.join(group)
            viewModel.join(group)
            runCurrent()

            assertEquals(1, api.joinCallCount)

            joinResponse.complete(
                Response.success(ApiResponse(true, ChatGroupPreview(id = 7L, name = group.name), "ok"))
            )
            advanceUntilIdle()
        } finally {
            Dispatchers.resetMain()
        }
    }
}
