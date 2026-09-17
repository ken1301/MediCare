package com.example.medicare.feature.admin.data.repository

import com.example.medicare.core.data.network.PageResponse
import com.example.medicare.core.data.network.requireData
import com.example.medicare.core.data.network.requireList
import com.example.medicare.core.data.network.requireSuccess
import com.example.medicare.feature.admin.data.AdminApi
import com.example.medicare.feature.admin.data.AdminDashboardStatsResponse
import com.example.medicare.feature.admin.data.AdminReportSummaryResponse
import com.example.medicare.feature.admin.data.AdminUserAuditLogItem
import com.example.medicare.feature.admin.data.AdminUserRoleUpdateRequest
import com.example.medicare.feature.admin.data.AdminUserRoleUpdateResponse
import com.example.medicare.feature.admin.data.AdminUserStatusUpdateRequest
import com.example.medicare.feature.admin.data.AdminUserStatusUpdateResponse
import com.example.medicare.feature.admin.data.AdminUserSummaryResponse

class AdminRepository(
    private val api: AdminApi
) {
    suspend fun getDashboardStats(): AdminDashboardStatsResponse {
        val response = api.getDashboardStats()
        return response.requireData(
            fallback = "Không thể tải thống kê quản trị",
            missingDataMessage = "Không nhận được dữ liệu thống kê"
        )
    }

    suspend fun getUsers(page: Int, size: Int, search: String?): List<AdminUserSummaryResponse> {
        val response = api.getUsers(page = page, size = size, search = search?.takeIf { it.isNotBlank() })
        return response.requireData("Không thể tải danh sách người dùng").content
    }

    suspend fun getUserAuditLogs(): List<AdminUserAuditLogItem> {
        return api.getUserAuditLogs().requireList("Không thể tải nhật ký override người dùng")
    }

    suspend fun updateUserStatus(userId: Long, status: String, reason: String): AdminUserStatusUpdateResponse {
        val response = api.updateUserStatus(
            userId = userId,
            request = AdminUserStatusUpdateRequest(status = status, reason = reason)
        )
        return response.requireData(
            fallback = "Không thể cập nhật trạng thái người dùng",
            missingDataMessage = "Không nhận được trạng thái mới"
        )
    }

    suspend fun updateUserRole(userId: Long, role: String, reason: String): AdminUserRoleUpdateResponse {
        val response = api.updateUserRole(
            userId = userId,
            request = AdminUserRoleUpdateRequest(role = role, reason = reason)
        )
        return response.requireData(
            fallback = "Không thể cập nhật quyền người dùng",
            missingDataMessage = "Không nhận được quyền mới"
        )
    }

    suspend fun getPendingReports(page: Int, size: Int): List<AdminReportSummaryResponse> {
        return getPendingReportsPage(page, size).content
    }

    suspend fun getPendingReportsPage(page: Int, size: Int): PageResponse<AdminReportSummaryResponse> {
        return api.getReportsPage(status = "PENDING", page = page, size = size)
            .requireData("Không thể tải danh sách báo cáo")
    }

    suspend fun deletePost(postId: Long) {
        api.deletePost(postId).requireSuccess("Không thể xóa bài viết vi phạm")
    }

    suspend fun deleteComment(commentId: Long) {
        api.deleteComment(commentId).requireSuccess("Không thể xóa bình luận vi phạm")
    }

    suspend fun deleteMessage(messageId: Long) {
        api.deleteMessage(messageId).requireSuccess("Không thể xóa tin nhắn vi phạm")
    }

    suspend fun dismissReport(reportId: Long) {
        api.dismissReport(reportId).requireSuccess("Không thể bỏ qua báo cáo")
    }
}
