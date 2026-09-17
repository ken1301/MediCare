package com.example.medicare.feature.community.presentation

import com.example.medicare.core.data.network.ApiResponse
import com.example.medicare.core.data.network.MediaApi
import com.example.medicare.core.data.network.MediaUploadResponse
import com.example.medicare.feature.community.domain.model.PageResponse
import com.example.medicare.feature.community.data.remote.CommunityApi
import com.example.medicare.feature.community.data.repository.CommunityRepository
import com.example.medicare.feature.community.domain.model.CreateGroupCreationRequest
import com.example.medicare.feature.community.domain.model.GroupCreationRequest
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
import org.junit.Test
import retrofit2.Response

@OptIn(ExperimentalCoroutinesApi::class)
class CreateGroupRequestViewModelTest {
    @Test
    fun duplicateSubmit_callsCreateApiOnce() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val createCalls = AtomicInteger(0)
            val api = proxyCommunityApi(createCalls)
            val viewModel = CreateGroupRequestViewModel(
                CommunityRepository(api, proxyMediaApi())
            )
            val request = CreateGroupCreationRequest(
                name = "Cardiology",
                shortDescription = "Heart health",
                detailedPurpose = "Share verified health information",
                category = "SPECIALTY",
                coverImageUrl = null,
                groupType = "SPECIALTY_PUBLIC",
                moderationIntent = null,
                communityRules = null,
            )

            viewModel.submitRequest(request) {}
            viewModel.submitRequest(request) {}
            advanceUntilIdle()

            assertEquals(1, createCalls.get())
        } finally {
            Dispatchers.resetMain()
        }
    }

    private fun proxyCommunityApi(createCalls: AtomicInteger): CommunityApi {
        val request = GroupCreationRequest(
            id = 1L,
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
        return Proxy.newProxyInstance(
            CommunityApi::class.java.classLoader,
            arrayOf(CommunityApi::class.java),
        ) { _, method, arguments ->
            when (method.name) {
                "createGroupRequest" -> {
                    createCalls.incrementAndGet()
                    Response.success(ApiResponse(true, request, "ok"))
                }
                "getMyGroupRequestsPage" -> Response.success(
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
                "toString" -> "CommunityApiProxy"
                "hashCode" -> System.identityHashCode(this)
                "equals" -> false
                else -> throw UnsupportedOperationException(method.name)
            }
        } as CommunityApi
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
}
