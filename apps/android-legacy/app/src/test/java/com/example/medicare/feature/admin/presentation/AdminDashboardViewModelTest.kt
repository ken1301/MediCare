package com.example.medicare.feature.admin.presentation

import com.example.medicare.core.data.network.ApiResponse
import com.example.medicare.core.data.network.PageResponse
import com.example.medicare.feature.admin.data.AdminApi
import com.example.medicare.feature.admin.data.AdminDashboardStatsResponse
import com.example.medicare.feature.admin.data.AdminReportSummaryResponse
import com.example.medicare.feature.admin.data.AdminUserAuditLogItem
import com.example.medicare.feature.admin.data.AdminUserRoleUpdateRequest
import com.example.medicare.feature.admin.data.AdminUserRoleUpdateResponse
import com.example.medicare.feature.admin.data.AdminUserStatusUpdateRequest
import com.example.medicare.feature.admin.data.AdminUserStatusUpdateResponse
import com.example.medicare.feature.admin.data.AdminUserSummaryResponse
import com.example.medicare.feature.admin.data.repository.AdminRepository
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
import java.io.IOException
import java.util.ArrayDeque

@OptIn(ExperimentalCoroutinesApi::class)
class AdminDashboardViewModelTest {

    @Test
    fun refresh_success_updatesStateWithStatsAndClearsLoading() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val stats = AdminDashboardStatsResponse(
                totalUsers = 100,
                totalDoctors = 10,
                pendingEkycCount = 5,
                moderationQueueCount = 2,
                trend = listOf(1, 2, 3)
            )
            val api = FakeDashboardAdminApi().apply {
                statsResponses += Response.success(
                    ApiResponse(success = true, data = stats, message = "ok")
                )
            }
            val repository = AdminRepository(api)
            val viewModel = AdminDashboardViewModel(repository, dispatcher)
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertFalse(state.isLoading)
            assertEquals(stats, state.stats)
            assertNull(state.error)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun refresh_userMessage_masksIOExceptionWithUrlAndClearsLoading() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val urlErrorMsg = "Failed to connect to http://internal-admin-service:8080/api/v1/admin/dashboard-stats"
            val api = FakeDashboardAdminApi().apply {
                statsExceptions += IOException(urlErrorMsg)
            }
            val repository = AdminRepository(api)
            val viewModel = AdminDashboardViewModel(repository, dispatcher)
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertFalse(state.isLoading)
            assertEquals("Không thể tải thống kê quản trị", state.error)
            assertFalse(state.error?.contains("http://") == true)
        } finally {
            Dispatchers.resetMain()
        }
    }
}

private class FakeDashboardAdminApi : AdminApi {
    val statsResponses = ArrayDeque<Response<ApiResponse<AdminDashboardStatsResponse>>>()
    val statsExceptions = ArrayDeque<Throwable>()

    override suspend fun getDashboardStats(): Response<ApiResponse<AdminDashboardStatsResponse>> {
        if (statsExceptions.isNotEmpty()) {
            throw statsExceptions.removeFirst()
        }
        return statsResponses.removeFirst()
    }

    override suspend fun getUsers(
        page: Int,
        size: Int,
        search: String?
    ): Response<ApiResponse<PageResponse<AdminUserSummaryResponse>>> {
        return Response.success(
            ApiResponse(
                success = true,
                data = PageResponse(content = emptyList(), page = page, size = size, totalElements = 0, totalPages = 0, last = true),
                message = "ok"
            )
        )
    }

    override suspend fun getUserAuditLogs(): Response<ApiResponse<List<AdminUserAuditLogItem>>> {
        return Response.success(ApiResponse(success = true, data = emptyList(), message = "ok"))
    }

    override suspend fun getUserAuditLogsPage(
        page: Int,
        size: Int
    ): Response<ApiResponse<PageResponse<AdminUserAuditLogItem>>> =
        Response.success(ApiResponse(success = true, data = PageResponse(page = page, size = size, last = true), message = "ok"))

    override suspend fun updateUserStatus(
        userId: Long,
        request: AdminUserStatusUpdateRequest
    ): Response<ApiResponse<AdminUserStatusUpdateResponse>> {
        throw UnsupportedOperationException("Not implemented for test")
    }

    override suspend fun updateUserRole(
        userId: Long,
        request: AdminUserRoleUpdateRequest
    ): Response<ApiResponse<AdminUserRoleUpdateResponse>> {
        throw UnsupportedOperationException("Not implemented for test")
    }

    override suspend fun getReports(
        status: String,
        page: Int,
        size: Int
    ): Response<ApiResponse<List<AdminReportSummaryResponse>>> {
        return Response.success(ApiResponse(success = true, data = emptyList(), message = "ok"))
    }

    override suspend fun getReportsPage(
        status: String,
        page: Int,
        size: Int
    ): Response<ApiResponse<PageResponse<AdminReportSummaryResponse>>> =
        Response.success(ApiResponse(success = true, data = PageResponse(page = page, size = size, last = true), message = "ok"))

    override suspend fun deletePost(postId: Long): Response<ApiResponse<Unit>> {
        return Response.success(ApiResponse(success = true, data = Unit, message = "ok"))
    }

    override suspend fun deleteComment(commentId: Long): Response<ApiResponse<Unit>> {
        return Response.success(ApiResponse(success = true, data = Unit, message = "ok"))
    }

    override suspend fun deleteMessage(messageId: Long): Response<ApiResponse<Unit>> {
        return Response.success(ApiResponse(success = true, data = Unit, message = "ok"))
    }

    override suspend fun dismissReport(reportId: Long): Response<ApiResponse<Unit>> {
        return Response.success(ApiResponse(success = true, data = Unit, message = "ok"))
    }
}
