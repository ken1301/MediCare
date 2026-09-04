package com.example.medicare.feature.chat.presentation

import com.example.medicare.core.data.network.ApiResponse
import com.example.medicare.feature.chat.domain.model.ChatGroup
import com.example.medicare.feature.chat.domain.model.ChatGroupPreview
import com.example.medicare.feature.community.data.repository.CommunityRepository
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
            val staleResponse = CompletableDeferred<Response<ApiResponse<List<ChatGroup>>>>()
            val freshGroup = ChatGroup(id = 2L, name = "Fresh group")
            val api = FakeCommunityApi().apply {
                myGroupsHandler = {
                    if (myGroupsCallCount == 1) staleResponse.await()
                    else Response.success(ApiResponse(true, listOf(freshGroup), "ok"))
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

            staleResponse.complete(Response.success(ApiResponse(true, listOf(ChatGroup(1L, "Stale group")), "ok")))
            advanceUntilIdle()

            assertEquals(listOf(freshGroup), viewModel.uiState.value.myGroups)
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