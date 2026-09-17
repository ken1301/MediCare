package com.example.medicare.feature.admin.presentation

import com.example.medicare.core.data.network.ApiResponse
import com.example.medicare.core.data.network.PageResponse
import com.example.medicare.feature.admin.data.AdminApi
import com.example.medicare.feature.admin.data.AdminDashboardStatsResponse
import com.example.medicare.feature.admin.data.AdminReportSummaryResponse
import com.example.medicare.feature.admin.data.AdminUserRoleUpdateRequest
import com.example.medicare.feature.admin.data.AdminUserRoleUpdateResponse
import com.example.medicare.feature.admin.data.AdminUserStatusUpdateRequest
import com.example.medicare.feature.admin.data.AdminUserStatusUpdateResponse
import com.example.medicare.feature.admin.data.AdminUserSummaryResponse
import com.example.medicare.feature.admin.data.AdminUserAuditLogItem
import com.example.medicare.feature.admin.data.repository.AdminRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import java.io.IOException
import java.util.ArrayDeque
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

@OptIn(ExperimentalCoroutinesApi::class)
class AdminUserManagementViewModelTest {

    @Test
    fun auditLogs_consumesAllPagesInServerOrder() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val api = FakeAdminApi().apply {
                auditPages += PageResponse(
                    content = listOf(AdminUserAuditLogItem(id = 1L, action = "BAN")),
                    page = 0,
                    size = 30,
                    totalElements = 2,
                    totalPages = 2,
                    last = false,
                )
                auditPages += PageResponse(
                    content = listOf(AdminUserAuditLogItem(id = 2L, action = "UNBAN")),
                    page = 1,
                    size = 30,
                    totalElements = 2,
                    totalPages = 2,
                    last = true,
                )
            }
            val viewModel = AdminUserManagementViewModel(AdminRepository(api), dispatcher)

            advanceUntilIdle()

            assertEquals(listOf(1L, 2L), viewModel.uiState.value.auditLogs.map { it.id })
            assertEquals(listOf(0, 1), api.auditPageCalls)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun toggleAdminRole_rejectsLockedAccountBeforeCallingApi() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val api = FakeAdminApi()
            val repository = AdminRepository(api)
            val viewModel = AdminUserManagementViewModel(repository, dispatcher)
            val bannedUser = user(status = "BANNED")

            advanceUntilIdle()
            viewModel.toggleAdminRole(bannedUser, "security review")
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertNotNull(state.error)
            assertTrue(api.roleUpdateCalls.isEmpty())
            assertTrue(state.pendingUserIds.isEmpty())
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun toggleUserStatus_updatesOptimisticStateWithRepositoryResult() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val api = FakeAdminApi().apply {
                statusResponses += Response.success(
                    ApiResponse(
                        success = true,
                        data = AdminUserStatusUpdateResponse(id = 7L, status = "BANNED"),
                        message = "ok",
                    )
                )
            }
            val repository = AdminRepository(api)
            val viewModel = AdminUserManagementViewModel(repository, dispatcher)
            val target = user(id = 7L, status = "ACTIVE")

            viewModel.toggleUserStatus(target, "policy violation")
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals("BANNED", state.optimisticStatuses[7L])
            assertTrue(state.pendingUserIds.isEmpty())
            assertNotNull(state.message)
            assertEquals("BANNED", api.statusUpdateCalls.single().status)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun toggleAdminRole_rollsBackOptimisticRoleWhenRepositoryFails() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val api = FakeAdminApi().apply {
                roleResponses += errorRoleResponse("cannot update role")
            }
            val repository = AdminRepository(api)
            val viewModel = AdminUserManagementViewModel(repository, dispatcher)
            val target = user(id = 9L, role = "USER", status = "ACTIVE")

            viewModel.toggleAdminRole(target, "role review")
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(null, state.optimisticRoles[9L])
            assertTrue(state.pendingUserIds.isEmpty())
            assertNotNull(state.error)
            assertEquals("ADMIN", api.roleUpdateCalls.single().role)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun toggleUserStatus_sanitizesUrlInIOExceptionAndRestoresState() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val urlErrorMsg = "Failed to connect to http://internal-admin-service:8080/api/v1/users/7/status"
            val api = FakeAdminApi().apply {
                statusExceptions += IOException(urlErrorMsg)
            }
            val repository = AdminRepository(api)
            val viewModel = AdminUserManagementViewModel(repository, dispatcher)
            val target = user(id = 7L, status = "ACTIVE")

            viewModel.toggleUserStatus(target, "policy violation")
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(null, state.optimisticStatuses[7L])
            assertTrue(state.pendingUserIds.isEmpty())
            assertEquals("Không thể cập nhật trạng thái người dùng", state.error)
            assertFalse(state.error?.contains("http://") == true)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun toggleAdminRole_sanitizesUrlInIOExceptionAndRestoresState() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val urlErrorMsg = "Failed to connect to https://internal-admin-service/api/v1/users/9/role"
            val api = FakeAdminApi().apply {
                roleExceptions += IOException(urlErrorMsg)
            }
            val repository = AdminRepository(api)
            val viewModel = AdminUserManagementViewModel(repository, dispatcher)
            val target = user(id = 9L, role = "USER", status = "ACTIVE")

            viewModel.toggleAdminRole(target, "promote user")
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(null, state.optimisticRoles[9L])
            assertTrue(state.pendingUserIds.isEmpty())
            assertEquals("Không thể cập nhật quyền người dùng", state.error)
            assertFalse(state.error?.contains("https://") == true)
        } finally {
            Dispatchers.resetMain()
        }
    }

    private fun user(
        id: Long = 1L,
        role: String = "USER",
        status: String = "ACTIVE",
    ): AdminUserSummaryResponse {
        return AdminUserSummaryResponse(
            id = id,
            email = "user$id@example.com",
            fullName = "User $id",
            role = role,
            status = status,
        )
    }

    private fun errorRoleResponse(message: String): Response<ApiResponse<AdminUserRoleUpdateResponse>> {
        return Response.error(
            400,
            """{"message":"$message"}""".toResponseBody("application/json".toMediaType())
        )
    }
}

private class FakeAdminApi : AdminApi {
    val statusResponses = ArrayDeque<Response<ApiResponse<AdminUserStatusUpdateResponse>>>()
    val roleResponses = ArrayDeque<Response<ApiResponse<AdminUserRoleUpdateResponse>>>()
    val statusExceptions = ArrayDeque<Throwable>()
    val roleExceptions = ArrayDeque<Throwable>()
    val statusUpdateCalls = mutableListOf<AdminUserStatusUpdateRequest>()
    val roleUpdateCalls = mutableListOf<AdminUserRoleUpdateRequest>()
    val auditPages = ArrayDeque<PageResponse<AdminUserAuditLogItem>>()
    val auditPageCalls = mutableListOf<Int>()

    override suspend fun getUserAuditLogs(): Response<ApiResponse<List<AdminUserAuditLogItem>>> =
        Response.success(ApiResponse(success = true, data = emptyList(), message = "ok"))

    override suspend fun getUserAuditLogsPage(
        page: Int,
        size: Int
    ): Response<ApiResponse<PageResponse<AdminUserAuditLogItem>>> {
        auditPageCalls += page
        return Response.success(ApiResponse(success = true, data = auditPages.removeFirst(), message = "ok"))
    }

    override suspend fun getDashboardStats(): Response<ApiResponse<AdminDashboardStatsResponse>> {
        return Response.success(ApiResponse(success = true, data = AdminDashboardStatsResponse(), message = "ok"))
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
                message = "ok",
            )
        )
    }

    override suspend fun updateUserStatus(
        userId: Long,
        request: AdminUserStatusUpdateRequest
    ): Response<ApiResponse<AdminUserStatusUpdateResponse>> {
        statusUpdateCalls += request
        if (statusExceptions.isNotEmpty()) {
            throw statusExceptions.removeFirst()
        }
        return statusResponses.removeFirst()
    }

    override suspend fun updateUserRole(
        userId: Long,
        request: AdminUserRoleUpdateRequest
    ): Response<ApiResponse<AdminUserRoleUpdateResponse>> {
        roleUpdateCalls += request
        if (roleExceptions.isNotEmpty()) {
            throw roleExceptions.removeFirst()
        }
        return roleResponses.removeFirst()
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
