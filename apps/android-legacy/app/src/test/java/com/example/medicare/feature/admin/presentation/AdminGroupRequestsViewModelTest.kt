package com.example.medicare.feature.admin.presentation

import com.example.medicare.core.data.network.ApiResponse
import com.example.medicare.core.data.network.MediaApi
import com.example.medicare.core.data.network.MediaUploadResponse
import com.example.medicare.feature.chat.domain.model.ChatGroup
import com.example.medicare.feature.community.data.remote.CommunityApi
import com.example.medicare.feature.community.data.repository.CommunityRepository
import com.example.medicare.feature.community.domain.model.GroupCreationRequest
import com.example.medicare.feature.community.domain.model.PageResponse
import java.lang.reflect.Proxy
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import retrofit2.Response

@OptIn(ExperimentalCoroutinesApi::class)
class AdminGroupRequestsViewModelTest {

    @Test
    fun approveRequest_refreshesBeforePublishingSuccessMessage() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val harness = proxyCommunityApi()
            val viewModel = AdminGroupRequestsViewModel(
                CommunityRepository(harness.api, proxyMediaApi())
            )
            advanceUntilIdle()
            harness.adminRequestReads.set(0)
            harness.groupReads.set(0)

            viewModel.approveRequest(11L)
            advanceUntilIdle()

            assertEquals(1, harness.approveCalls.get())
            assertEquals(1, harness.adminRequestReads.get())
            assertEquals(1, harness.groupReads.get())
            assertEquals("Yêu cầu đã được duyệt.", viewModel.uiState.value.message)
            assertNull(viewModel.uiState.value.actingRequestId)
            assertFalse(viewModel.uiState.value.isLoading)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun approveRequest_rejectsNonPositiveIdBeforeRepositoryCall() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val harness = proxyCommunityApi()
            val viewModel = AdminGroupRequestsViewModel(
                CommunityRepository(harness.api, proxyMediaApi())
            )
            advanceUntilIdle()
            harness.approveCalls.set(0)

            viewModel.approveRequest(0L)
            advanceUntilIdle()

            assertEquals(0, harness.approveCalls.get())
            assertEquals("Nhóm không hợp lệ", viewModel.uiState.value.error)
            assertNull(viewModel.uiState.value.actingRequestId)
        } finally {
            Dispatchers.resetMain()
        }
    }

    private fun proxyCommunityApi(): ApiHarness {
        val request = GroupCreationRequest(
            id = 11L,
            requesterId = 42L,
            groupType = "SPECIALTY_PUBLIC",
            name = "Cardiology",
            shortDescription = "Heart health",
            detailedPurpose = "Share verified health information",
            category = "SPECIALTY",
            coverImageUrl = null,
            status = "PENDING",
            rejectionReason = null,
            reviewerId = null,
            reviewedAt = null,
            createdAt = null,
        )
        val adminRequestReads = AtomicInteger()
        val groupReads = AtomicInteger()
        val approveCalls = AtomicInteger()
        val api = Proxy.newProxyInstance(
            CommunityApi::class.java.classLoader,
            arrayOf(CommunityApi::class.java),
        ) { _, method, arguments ->
            when (method.name) {
                "getAdminGroupRequestsPage" -> {
                    adminRequestReads.incrementAndGet()
                    Response.success(
                        ApiResponse(
                            true,
                            PageResponse(
                                content = listOf(request),
                                page = arguments!![0] as Int,
                                size = arguments[1] as Int,
                                totalElements = 1L,
                                totalPages = 1,
                                last = true,
                            ),
                            "ok"
                        )
                    )
                }
                "discoverGroupsPage" -> {
                    groupReads.incrementAndGet()
                    Response.success(
                        ApiResponse(
                            true,
                            PageResponse(
                                content = listOf(ChatGroup(id = 21L, name = "Heart")),
                                page = arguments!![1] as Int,
                                size = arguments[2] as Int,
                                totalElements = 1L,
                                totalPages = 1,
                                last = true,
                            ),
                            "ok"
                        )
                    )
                }
                "approveGroupRequest" -> {
                    approveCalls.incrementAndGet()
                    Response.success(ApiResponse(true, Unit, "ok"))
                }
                "toString" -> "CommunityApiProxy"
                "hashCode" -> System.identityHashCode(this)
                "equals" -> false
                else -> throw UnsupportedOperationException(method.name)
            }
        } as CommunityApi
        return ApiHarness(api, adminRequestReads, groupReads, approveCalls)
    }

    private fun proxyMediaApi(): MediaApi = Proxy.newProxyInstance(
        MediaApi::class.java.classLoader,
        arrayOf(MediaApi::class.java),
    ) { _, method, _ ->
        when (method.name) {
            "upload" -> Response.success(
                ApiResponse(
                    true,
                    MediaUploadResponse("file", "image/jpeg", 0L, "https://example.test/file"),
                    "ok",
                )
            )
            "toString" -> "MediaApiProxy"
            "hashCode" -> System.identityHashCode(this)
            "equals" -> false
            else -> throw UnsupportedOperationException(method.name)
        }
    } as MediaApi

    private data class ApiHarness(
        val api: CommunityApi,
        val adminRequestReads: AtomicInteger,
        val groupReads: AtomicInteger,
        val approveCalls: AtomicInteger,
    )
}
