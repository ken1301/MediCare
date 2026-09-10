package com.medicare.backend.features.admin.controller;

import com.medicare.backend.core.api.ApiResponse;
import com.medicare.backend.core.api.PageResponse;
import com.medicare.backend.features.admin.dto.request.AdminUserRoleUpdateRequest;
import com.medicare.backend.features.admin.dto.request.AdminUserStatusUpdateRequest;
import com.medicare.backend.features.admin.dto.response.AdminDashboardStatsResponse;
import com.medicare.backend.features.admin.dto.response.AdminUserAuditLogResponse;
import com.medicare.backend.features.admin.dto.response.AdminUserRoleUpdateResponse;
import com.medicare.backend.features.admin.dto.response.AdminUserStatusUpdateResponse;
import com.medicare.backend.features.admin.dto.response.AdminUserSummaryResponse;
import com.medicare.backend.features.admin.service.AdminService;
import com.medicare.backend.features.auth.entity.User;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/admin")
@RequiredArgsConstructor
@Tag(name = "Admin", description = "Admin Management APIs")
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {

    private final AdminService adminService;

    @GetMapping("/dashboard-stats")
    @Operation(summary = "Get admin dashboard statistics")
    public ApiResponse<AdminDashboardStatsResponse> getDashboardStats() {
        AdminDashboardStatsResponse response = adminService.getDashboardStats();
        return ApiResponse.success(response);
    }

    @GetMapping("/users")
    @Operation(summary = "Get paginated list of users")
    public ApiResponse<PageResponse<AdminUserSummaryResponse>> getUsers(
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "20") int size,
            @RequestParam(value = "search", required = false) String search) {
        PageResponse<AdminUserSummaryResponse> response = adminService.getUsers(page, size, search);
        return ApiResponse.success(response);
    }

    @GetMapping("/user-audit-logs")
    @Operation(summary = "Get recent admin user override audit logs")
    public ApiResponse<List<AdminUserAuditLogResponse>> getRecentUserAuditLogs() {
        return ApiResponse.success(adminService.getRecentUserAuditLogs());
    }

    @GetMapping("/user-audit-logs/v2")
    @Operation(summary = "Get paginated admin user override audit logs")
    public ApiResponse<PageResponse<AdminUserAuditLogResponse>> getUserAuditLogsPage(
            @PageableDefault(size = 30, sort = {"createdAt", "id"}, direction = Sort.Direction.DESC)
            Pageable pageable) {
        return ApiResponse.success(adminService.getUserAuditLogsPage(pageable));
    }

    @PatchMapping("/users/{userId}/status")
    @Operation(summary = "Update user status (ACTIVE/BANNED)")
    public ApiResponse<AdminUserStatusUpdateResponse> updateUserStatus(
            @PathVariable("userId") Long userId,
            @RequestBody @Valid AdminUserStatusUpdateRequest request,
            @AuthenticationPrincipal User currentAdmin) {
        AdminUserStatusUpdateResponse response = adminService.updateUserStatus(userId, request, currentAdmin);
        return ApiResponse.success("User status updated successfully", response);
    }

    @PatchMapping("/users/{userId}/role")
    @Operation(summary = "Update user role (USER/ADMIN)")
    public ApiResponse<AdminUserRoleUpdateResponse> updateUserRole(
            @PathVariable("userId") Long userId,
            @RequestBody @Valid AdminUserRoleUpdateRequest request,
            @AuthenticationPrincipal User currentAdmin) {
        AdminUserRoleUpdateResponse response = adminService.updateUserRole(userId, request, currentAdmin);
        return ApiResponse.success("User role updated successfully", response);
    }
}
