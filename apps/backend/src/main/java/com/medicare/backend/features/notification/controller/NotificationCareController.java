package com.medicare.backend.features.notification.controller;

import com.medicare.backend.core.api.ApiResponse;
import com.medicare.backend.features.appointment.repository.AppointmentRepository;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.family.util.FamilySecurityUtil;
import com.medicare.backend.features.growth.repository.GrowthRecordRepository;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import com.medicare.backend.features.medication.repository.MedicationLogRepository;
import com.medicare.backend.features.notification.entity.Notification;
import com.medicare.backend.features.notification.repository.NotificationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class NotificationCareController {
    private final NotificationRepository notifications;
    private final MedicationLogRepository logs;
    private final AppointmentRepository appointments;
    private final GrowthRecordRepository growth;
    private final FamilySecurityUtil security;

    public record Target(String referenceType, Long referenceId, Long profileId, Long familyId) {}

    @GetMapping("/notifications/{id}/care-target")
    @PreAuthorize("hasAnyRole('USER', 'DOCTOR')")
    @Transactional(readOnly = true)
    public ApiResponse<Target> resolve(@PathVariable("id") Long id, @AuthenticationPrincipal User user) {
        Notification notification = notifications.findById(id)
                .filter(item -> item.getUser().getId().equals(user.getId()))
                .orElseThrow(this::unavailable);
        Long ref = notification.getReferenceId();
        if (ref == null || notification.getReferenceType() == null) throw unavailable();
        HealthProfile owner = (switch (notification.getReferenceType()) {
            case "MEDICATION_LOG" -> logs.findById(ref).map(log -> log.getMedication().getHealthProfile());
            case "APPOINTMENT" -> appointments.findById(ref).map(row -> row.getHealthProfile());
            case "GROWTH_RECORD" -> growth.findById(ref).map(row -> row.getHealthProfile());
            default -> throw unavailable();
        }).orElseThrow(this::unavailable);
        HealthProfile profile = security.checkCanReadHealthProfile(owner.getId());
        return ApiResponse.success("Đã kiểm tra quyền xem", new Target(notification.getReferenceType(), ref,
                profile.getId(), profile.getFamily() == null ? null : profile.getFamily().getId()));
    }

    private AccessDeniedException unavailable() {
        return new AccessDeniedException("Thông báo không còn khả dụng");
    }
}
