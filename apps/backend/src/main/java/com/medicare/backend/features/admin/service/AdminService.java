package com.medicare.backend.features.admin.service;

import com.medicare.backend.core.api.PageResponse;
import com.medicare.backend.features.admin.dto.request.AdminUserRoleUpdateRequest;
import com.medicare.backend.features.admin.dto.request.AdminUserStatusUpdateRequest;
import com.medicare.backend.features.admin.dto.response.AdminDashboardStatsResponse;
import com.medicare.backend.features.admin.dto.response.AdminUserAuditLogResponse;
import com.medicare.backend.features.admin.dto.response.AdminUserRoleUpdateResponse;
import com.medicare.backend.features.admin.dto.response.AdminUserStatusUpdateResponse;
import com.medicare.backend.features.admin.dto.response.AdminUserSummaryResponse;
import com.medicare.backend.features.auth.entity.User;
import org.springframework.data.domain.Pageable;

import java.util.List;

public interface AdminService {
    AdminDashboardStatsResponse getDashboardStats();
    PageResponse<AdminUserSummaryResponse> getUsers(int page, int size, String search);
    List<AdminUserAuditLogResponse> getRecentUserAuditLogs();
    PageResponse<AdminUserAuditLogResponse> getUserAuditLogsPage(Pageable pageable);
    AdminUserStatusUpdateResponse updateUserStatus(Long userId, AdminUserStatusUpdateRequest request, User currentAdmin);
    AdminUserRoleUpdateResponse updateUserRole(Long userId, AdminUserRoleUpdateRequest request, User currentAdmin);
}
