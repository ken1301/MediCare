package com.medicare.backend.features.admin.service.impl;

import com.medicare.backend.features.auth.service.impl.AccountDeletionServiceImpl;
import com.medicare.backend.core.api.PageResponse;
import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.core.exception.ResourceNotFoundException;
import com.medicare.backend.features.admin.dto.request.AdminUserRoleUpdateRequest;
import com.medicare.backend.features.admin.dto.request.AdminUserStatusUpdateRequest;
import com.medicare.backend.features.admin.dto.response.AdminDashboardStatsResponse;
import com.medicare.backend.features.admin.dto.response.AdminUserAuditLogResponse;
import com.medicare.backend.features.admin.dto.response.AdminUserRoleUpdateResponse;
import com.medicare.backend.features.admin.dto.response.AdminUserStatusUpdateResponse;
import com.medicare.backend.features.admin.dto.response.AdminUserSummaryResponse;
import com.medicare.backend.features.admin.entity.AdminUserAuditLog;
import com.medicare.backend.features.admin.enums.AdminUserAuditAction;
import com.medicare.backend.features.admin.repository.AdminUserAuditLogRepository;
import com.medicare.backend.features.admin.service.AdminService;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.auth.repository.UserRepository;
import com.medicare.backend.features.auth.service.RefreshTokenSessionService;
import com.medicare.backend.features.community.enums.ReportStatus;
import com.medicare.backend.features.community.repository.ReportTicketRepository;
import com.medicare.backend.features.doctorverification.enums.VerificationStatus;
import com.medicare.backend.features.doctorverification.repository.DoctorVerificationRepository;
import com.medicare.backend.features.notification.enums.NotificationType;
import com.medicare.backend.features.notification.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class AdminServiceImpl implements AdminService {

    private static final int MAX_USER_PAGE_SIZE = 100;

    private final UserRepository userRepository;
    private final DoctorVerificationRepository verificationRepository;
    private final ReportTicketRepository reportRepository;
    private final NotificationService notificationService;
    private final AdminUserAuditLogRepository adminUserAuditLogRepository;
    private final RefreshTokenSessionService refreshTokenSessionService;

    @Override
    @Transactional(readOnly = true)
    public AdminDashboardStatsResponse getDashboardStats() {
        long totalUsers = userRepository.count();
        long totalDoctors = userRepository.countByRole(Role.DOCTOR);
        long pendingEkycCount = verificationRepository.countByStatus(VerificationStatus.PENDING);
        long moderationQueueCount = reportRepository.countByStatus(ReportStatus.PENDING);

        // Tính toán xu hướng người dùng trong 7 ngày gần nhất (tính cả ngày hôm nay)
        java.time.Instant now = java.time.Instant.now();
        java.util.List<Long> trend = new java.util.ArrayList<>();
        for (int i = 6; i >= 0; i--) {
            // Lùi ngày vào cuối ngày (hoặc trừ đi i ngày)
            java.time.Instant targetTime = now.minus(java.time.Duration.ofDays(i));
            long countAtDay = userRepository.countByCreatedAtBefore(targetTime);
            trend.add(countAtDay);
        }

        return AdminDashboardStatsResponse.builder()
                .totalUsers(totalUsers)
                .totalDoctors(totalDoctors)
                .pendingEkycCount(pendingEkycCount)
                .moderationQueueCount(moderationQueueCount)
                .trend(trend)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<AdminUserSummaryResponse> getUsers(int page, int size, String search) {
        if (page < 0 || size < 1 || size > MAX_USER_PAGE_SIZE) {
            throw new BadRequestException("Tham số phân trang không hợp lệ");
        }
        Pageable pageable = PageRequest.of(page, size,
                Sort.by(Sort.Direction.DESC, "createdAt")
                        .and(Sort.by(Sort.Direction.DESC, "id")));
        Page<User> userPage;
        if (search == null || search.isBlank()) {
            userPage = userRepository.findAll(pageable);
        } else {
            userPage = userRepository.findByEmailContainingIgnoreCaseOrFullNameContainingIgnoreCase(search, search, pageable);
        }

        Page<AdminUserSummaryResponse> responsePage = userPage.map(user -> AdminUserSummaryResponse.builder()
                .id(user.getId())
                .email(user.getEmail())
                .fullName(user.getFullName())
                .role(user.getRole().name())
                .status(AccountDeletionServiceImpl.isDeletedAccount(user)
                        ? "DELETED"
                        : user.getIsActive() ? "ACTIVE" : "BANNED")
                .build());

        return PageResponse.of(responsePage);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AdminUserAuditLogResponse> getRecentUserAuditLogs() {
        return adminUserAuditLogRepository.findTop20WithUsersByOrderByCreatedAtDesc()
                .stream()
                .map(this::toAuditLogResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<AdminUserAuditLogResponse> getUserAuditLogsPage(Pageable pageable) {
        return PageResponse.of(adminUserAuditLogRepository
                .findPageWithUsersByOrderByCreatedAtDesc(pageable)
                .map(this::toAuditLogResponse));
    }

    private AdminUserAuditLogResponse toAuditLogResponse(AdminUserAuditLog log) {
        return AdminUserAuditLogResponse.builder()
                .id(log.getId())
                .action(log.getAction() != null ? log.getAction().name() : null)
                .actorId(log.getActor() != null ? log.getActor().getId() : null)
                .actorName(log.getActor() != null ? log.getActor().getFullName() : null)
                .targetUserId(log.getTargetUser() != null ? log.getTargetUser().getId() : null)
                .targetUserName(log.getTargetUser() != null ? log.getTargetUser().getFullName() : null)
                .targetUserEmail(log.getTargetUser() != null ? log.getTargetUser().getEmail() : null)
                .previousRole(log.getPreviousRole())
                .newRole(log.getNewRole())
                .previousStatus(log.getPreviousStatus())
                .newStatus(log.getNewStatus())
                .reason(log.getReason())
                .createdAt(log.getCreatedAt())
                .build();
    }

    @Override
    @Transactional
    public AdminUserStatusUpdateResponse updateUserStatus(Long userId, AdminUserStatusUpdateRequest request, User currentAdmin) {
        if (request == null) {
            throw new BadRequestException("Admin user status request is required");
        }
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id " + userId));
        rejectDeletedAccount(user);
        String normalizedReason = requireNormalizedReason(request.getReason());
        boolean isActive = !"BANNED".equalsIgnoreCase(request.getStatus());
        String previousStatus = user.getIsActive() ? "ACTIVE" : "BANNED";
        String newStatus = isActive ? "ACTIVE" : "BANNED";

        if (!isActive && currentAdmin != null && user.getId().equals(currentAdmin.getId())) {
            throw new BadRequestException("Admin không thể tự khóa tài khoản của chính mình");
        }
        if (!isActive && user.getRole() == Role.ADMIN && userRepository.countByRoleAndIsActiveTrue(Role.ADMIN) <= 1) {
            throw new BadRequestException("Không thể khóa admin hoạt động cuối cùng của hệ thống");
        }
        if (previousStatus.equals(newStatus)) {
            throw new BadRequestException("Tài khoản đã ở trạng thái " + newStatus);
        }

        user.setIsActive(isActive);
        userRepository.save(user);
        if (!isActive) {
            refreshTokenSessionService.revokeAll(user);
        }
        saveUserAuditLog(
                currentAdmin,
                user,
                isActive ? AdminUserAuditAction.USER_REACTIVATED : AdminUserAuditAction.USER_BANNED,
                user.getRole().name(),
                user.getRole().name(),
                previousStatus,
                newStatus,
                normalizedReason
        );
        notificationService.createNotificationForUser(
                user,
                isActive ? "Tài khoản đã được mở lại" : "Tài khoản đã bị khóa",
                isActive
                        ? "Tài khoản MediCare của bạn đã được quản trị viên mở lại. Lý do: " + normalizedReason
                        : "Tài khoản MediCare của bạn đã bị quản trị viên khóa. Lý do: " + normalizedReason,
                NotificationType.SYSTEM,
                "ADMIN_USER_STATUS",
                user.getId()
        );

        return AdminUserStatusUpdateResponse.builder()
                .id(user.getId())
                .status(newStatus)
                .build();
    }

    @Override
    @Transactional
    public AdminUserRoleUpdateResponse updateUserRole(Long userId, AdminUserRoleUpdateRequest request, User currentAdmin) {
        if (request == null) {
            throw new BadRequestException("Admin user role request is required");
        }
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id " + userId));
        rejectDeletedAccount(user);
        String normalizedReason = requireNormalizedReason(request.getReason());
        Role targetRole = parseManageableRole(request.getRole());
        String previousRole = user.getRole().name();

        if (currentAdmin != null && user.getId().equals(currentAdmin.getId()) && targetRole != Role.ADMIN) {
            throw new BadRequestException("Admin không thể tự hạ quyền quản trị của chính mình");
        }
        if (user.getRole() == Role.ADMIN && targetRole != Role.ADMIN && userRepository.countByRoleAndIsActiveTrue(Role.ADMIN) <= 1) {
            throw new BadRequestException("Không thể hạ quyền admin hoạt động cuối cùng của hệ thống");
        }
        if (targetRole == Role.ADMIN && !user.getIsActive()) {
            throw new BadRequestException("Không thể cấp quyền admin cho tài khoản đang bị khóa");
        }
        if (user.getRole() == targetRole) {
            throw new BadRequestException("Người dùng đã có quyền " + targetRole.name());
        }

        user.setRole(targetRole);
        userRepository.save(user);
        refreshTokenSessionService.revokeAll(user);
        saveUserAuditLog(
                currentAdmin,
                user,
                targetRole == Role.ADMIN ? AdminUserAuditAction.ADMIN_ROLE_GRANTED : AdminUserAuditAction.ADMIN_ROLE_REVOKED,
                previousRole,
                targetRole.name(),
                user.getIsActive() ? "ACTIVE" : "BANNED",
                user.getIsActive() ? "ACTIVE" : "BANNED",
                normalizedReason
        );
        notificationService.createNotificationForUser(
                user,
                targetRole == Role.ADMIN ? "Bạn đã được cấp quyền admin" : "Quyền admin đã được gỡ",
                targetRole == Role.ADMIN
                        ? "Bạn đã được cấp quyền truy cập khu vực quản trị MediCare. Lý do: " + normalizedReason
                        : "Quyền truy cập khu vực quản trị MediCare của bạn đã được gỡ. Lý do: " + normalizedReason,
                NotificationType.SYSTEM,
                "ADMIN_USER_ROLE",
                user.getId()
        );

        return AdminUserRoleUpdateResponse.builder()
                .id(user.getId())
                .role(user.getRole().name())
                .build();
    }

    private void saveUserAuditLog(
            User actor,
            User targetUser,
            AdminUserAuditAction action,
            String previousRole,
            String newRole,
            String previousStatus,
            String newStatus,
            String reason
    ) {
        if (actor == null) {
            return;
        }
        adminUserAuditLogRepository.save(AdminUserAuditLog.builder()
                .actor(actor)
                .targetUser(targetUser)
                .action(action)
                .previousRole(previousRole)
                .newRole(newRole)
                .previousStatus(previousStatus)
                .newStatus(newStatus)
                .reason(reason)
                .build());
    }

    private Role parseManageableRole(String rawRole) {
        String normalized = rawRole == null ? "" : rawRole.trim().replace("ROLE_", "").toUpperCase(Locale.ROOT);
        try {
            Role role = Role.valueOf(normalized);
            if (role == Role.DOCTOR) {
                throw new BadRequestException("Quyền bác sĩ phải được xử lý qua quy trình duyệt hồ sơ bác sĩ");
            }
            return role;
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("Role không hợp lệ. Chỉ hỗ trợ USER hoặc ADMIN");
        }
    }

    private String requireNormalizedReason(String reason) {
        if (reason == null || reason.isBlank()) {
            throw new BadRequestException("Lý do thao tác không được để trống");
        }
        return reason.trim();
    }

    private void rejectDeletedAccount(User user) {
        if (AccountDeletionServiceImpl.isDeletedAccount(user)) {
            throw new BadRequestException("Tài khoản này đã bị xóa nên không thể đổi trạng thái hoặc quyền");
        }
    }
}
