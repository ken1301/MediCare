package com.medicare.backend.features.admin.service.impl;

import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.features.admin.dto.request.AdminUserRoleUpdateRequest;
import com.medicare.backend.features.admin.dto.request.AdminUserStatusUpdateRequest;
import com.medicare.backend.features.admin.repository.AdminUserAuditLogRepository;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.auth.repository.UserRepository;
import com.medicare.backend.features.auth.service.RefreshTokenSessionService;
import com.medicare.backend.features.community.repository.ReportTicketRepository;
import com.medicare.backend.features.doctorverification.repository.DoctorVerificationRepository;
import com.medicare.backend.features.notification.enums.NotificationType;
import com.medicare.backend.features.notification.service.NotificationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.util.Optional;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminServiceImplTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private DoctorVerificationRepository verificationRepository;
    @Mock
    private ReportTicketRepository reportRepository;
    @Mock
    private NotificationService notificationService;
    @Mock
    private AdminUserAuditLogRepository adminUserAuditLogRepository;
    @Mock
    private RefreshTokenSessionService refreshTokenSessionService;

    @InjectMocks
    private AdminServiceImpl adminService;

    @Test
    void getUsers_rejectsUnsafePageBoundsBeforeQuerying() {
        assertThrows(BadRequestException.class, () -> adminService.getUsers(-1, 20, null));
        assertThrows(BadRequestException.class, () -> adminService.getUsers(0, 0, null));
        assertThrows(BadRequestException.class, () -> adminService.getUsers(0, 101, null));

        verifyNoInteractions(userRepository);
    }

    @Test
    void getUserAuditLogsPage_mapsAuditUsersAndPreservesCount() {
        User actor = admin(1L);
        User target = user(3L);
        com.medicare.backend.features.admin.entity.AdminUserAuditLog audit =
                com.medicare.backend.features.admin.entity.AdminUserAuditLog.builder()
                        .actor(actor)
                        .targetUser(target)
                        .reason("Policy enforcement")
                        .build();
        audit.setId(8L);

        when(adminUserAuditLogRepository.findPageWithUsersByOrderByCreatedAtDesc(any(PageRequest.class)))
                .thenReturn(new PageImpl<>(java.util.List.of(audit), PageRequest.of(0, 1), 5));

        var response = adminService.getUserAuditLogsPage(PageRequest.of(0, 1));

        assertEquals(1, response.getContent().size());
        assertEquals(5, response.getTotalElements());
        assertEquals(8L, response.getContent().get(0).getId());
        assertEquals(1L, response.getContent().get(0).getActorId());
        assertEquals(3L, response.getContent().get(0).getTargetUserId());
    }

    @Test
    void updateUserStatus_rejectsNullPayloadBeforeLookupOrMutation() {
        assertThrows(BadRequestException.class,
                () -> adminService.updateUserStatus(3L, null, admin(1L)));

        verifyNoInteractions(userRepository, notificationService, adminUserAuditLogRepository,
                refreshTokenSessionService);
    }

    @Test
    void updateUserRole_rejectsNullPayloadBeforeLookupOrMutation() {
        assertThrows(BadRequestException.class,
                () -> adminService.updateUserRole(3L, null, admin(1L)));

        verifyNoInteractions(userRepository, notificationService, adminUserAuditLogRepository,
                refreshTokenSessionService);
    }

    @Test
    void deletedAccounts_cannotBeUnlockedOrPromoted() {
        User deleted = user(5L);
        deleted.setEmail("deleted+5@invalid.medicare.local");
        deleted.setIsActive(false);
        when(userRepository.findById(5L)).thenReturn(Optional.of(deleted));
        AdminUserStatusUpdateRequest unlock = new AdminUserStatusUpdateRequest();
        unlock.setStatus("ACTIVE");
        unlock.setReason("Thử mở lại");
        AdminUserRoleUpdateRequest promote = new AdminUserRoleUpdateRequest();
        promote.setRole("ADMIN");
        promote.setReason("Thử cấp quyền");

        assertThrows(BadRequestException.class, () -> adminService.updateUserStatus(5L, unlock, admin(1L)));
        assertThrows(BadRequestException.class, () -> adminService.updateUserRole(5L, promote, admin(1L)));

        verify(userRepository, never()).save(deleted);
    }

    @Test
    void updateUserStatus_rejectsSelfBan() {
        User admin = admin(1L);
        AdminUserStatusUpdateRequest request = new AdminUserStatusUpdateRequest();
        request.setStatus("BANNED");
        request.setReason("Testing self-ban protection");

        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));

        assertThrows(BadRequestException.class, () -> adminService.updateUserStatus(1L, request, admin));

        verify(userRepository, never()).save(admin);
    }

    @Test
    void updateUserStatus_rejectsBanningLastActiveAdmin() {
        User targetAdmin = admin(2L);
        User currentAdmin = admin(1L);
        AdminUserStatusUpdateRequest request = new AdminUserStatusUpdateRequest();
        request.setStatus("BANNED");
        request.setReason("Testing last admin protection");

        when(userRepository.findById(2L)).thenReturn(Optional.of(targetAdmin));
        when(userRepository.countByRoleAndIsActiveTrue(Role.ADMIN)).thenReturn(1L);

        assertThrows(BadRequestException.class, () -> adminService.updateUserStatus(2L, request, currentAdmin));

        verify(userRepository, never()).save(targetAdmin);
    }

    @Test
    void updateUserRole_rejectsDemotingLastActiveAdmin() {
        User targetAdmin = admin(2L);
        User currentAdmin = admin(1L);
        AdminUserRoleUpdateRequest request = new AdminUserRoleUpdateRequest();
        request.setRole("USER");
        request.setReason("Testing last admin demotion protection");

        when(userRepository.findById(2L)).thenReturn(Optional.of(targetAdmin));
        when(userRepository.countByRoleAndIsActiveTrue(Role.ADMIN)).thenReturn(1L);

        assertThrows(BadRequestException.class, () -> adminService.updateUserRole(2L, request, currentAdmin));

        verify(userRepository, never()).save(targetAdmin);
    }

    @Test
    void updateUserRole_rejectsSelfDemotion() {
        User currentAdmin = admin(1L);
        AdminUserRoleUpdateRequest request = new AdminUserRoleUpdateRequest();
        request.setRole("USER");
        request.setReason("Testing self demotion protection");

        when(userRepository.findById(1L)).thenReturn(Optional.of(currentAdmin));

        assertThrows(BadRequestException.class, () -> adminService.updateUserRole(1L, request, currentAdmin));

        verify(userRepository, never()).save(currentAdmin);
    }

    @Test
    void updateUserRole_rejectsGrantingAdminToBannedUser() {
        User user = User.builder()
                .email("user@example.com")
                .fullName("User")
                .role(Role.USER)
                .isActive(false)
                .build();
        user.setId(3L);
        AdminUserRoleUpdateRequest request = new AdminUserRoleUpdateRequest();
        request.setRole("ADMIN");
        request.setReason("Testing inactive admin grant protection");

        when(userRepository.findById(3L)).thenReturn(Optional.of(user));

        assertThrows(BadRequestException.class, () -> adminService.updateUserRole(3L, request, admin(1L)));

        verify(userRepository, never()).save(user);
    }

    @Test
    void updateUserStatus_notifiesUserWhenAccountIsBanned() {
        User user = user(3L);
        AdminUserStatusUpdateRequest request = new AdminUserStatusUpdateRequest();
        request.setStatus("BANNED");
        request.setReason("User violated moderation policy");

        when(userRepository.findById(3L)).thenReturn(Optional.of(user));
        when(userRepository.save(user)).thenReturn(user);

        var response = adminService.updateUserStatus(3L, request, admin(1L));

        assertEquals("BANNED", response.getStatus());
        verify(notificationService).createNotificationForUser(
                eq(user),
                contains("khóa"),
                contains("quản trị viên"),
                eq(NotificationType.SYSTEM),
                eq("ADMIN_USER_STATUS"),
                eq(3L)
        );
        verify(refreshTokenSessionService).revokeAll(user);
    }

    @Test
    void updateUserRole_parsesLowercaseRoleIndependentlyOfDefaultLocale() {
        User user = user(3L);
        AdminUserRoleUpdateRequest request = new AdminUserRoleUpdateRequest();
        request.setRole("admin");
        request.setReason("Locale stability regression");

        when(userRepository.findById(3L)).thenReturn(Optional.of(user));
        when(userRepository.save(user)).thenReturn(user);

        Locale previousLocale = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            var response = adminService.updateUserRole(3L, request, admin(1L));

            assertEquals("ADMIN", response.getRole());
        } finally {
            Locale.setDefault(previousLocale);
        }
    }

    @Test
    void updateUserRole_notifiesUserWhenAdminRoleIsGranted() {
        User user = user(3L);
        AdminUserRoleUpdateRequest request = new AdminUserRoleUpdateRequest();
        request.setRole("ADMIN");
        request.setReason("On-call operations coverage");

        when(userRepository.findById(3L)).thenReturn(Optional.of(user));
        when(userRepository.save(user)).thenReturn(user);

        var response = adminService.updateUserRole(3L, request, admin(1L));

        assertEquals("ADMIN", response.getRole());
        verify(notificationService).createNotificationForUser(
                eq(user),
                contains("admin"),
                contains("quản trị"),
                eq(NotificationType.SYSTEM),
                eq("ADMIN_USER_ROLE"),
                eq(3L)
        );
        verify(refreshTokenSessionService).revokeAll(user);
    }

    private static User admin(Long id) {
        User admin = User.builder()
                .email("admin" + id + "@example.com")
                .fullName("Admin " + id)
                .role(Role.ADMIN)
                .isActive(true)
                .build();
        admin.setId(id);
        return admin;
    }

    private static User user(Long id) {
        User user = User.builder()
                .email("user" + id + "@example.com")
                .fullName("User " + id)
                .role(Role.USER)
                .isActive(true)
                .build();
        user.setId(id);
        return user;
    }
}
