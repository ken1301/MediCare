package com.carenest.backend.features.medication.job;

import com.carenest.backend.features.auth.entity.User;
import com.carenest.backend.features.family.entity.Family;
import com.carenest.backend.features.family.entity.FamilyMember;
import com.carenest.backend.features.family.repository.FamilyMemberRepository;
import com.carenest.backend.features.healthprofile.entity.HealthProfile;
import com.carenest.backend.features.medication.entity.MedicationLog;
import com.carenest.backend.features.medication.enums.MedicationLogStatus;
import com.carenest.backend.features.medication.repository.MedicationLogRepository;
import com.carenest.backend.features.notification.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class MedicationReminderProcessor {

    private final MedicationLogRepository medicationLogRepository;
    private final FamilyMemberRepository familyMemberRepository;
    private final NotificationService notificationService;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void process(Long logId) {
        MedicationLog logItem = medicationLogRepository.findById(logId).orElse(null);
        if (logItem == null
                || Boolean.TRUE.equals(logItem.getIsNotified())
                || logItem.getStatus() != MedicationLogStatus.PENDING) {
            return;
        }

        HealthProfile profile = logItem.getMedication().getHealthProfile();
        if (profile.getDeletedAt() != null) {
            return;
        }

        logItem.setIsNotified(true);
        medicationLogRepository.saveAndFlush(logItem);

        notificationService.createMedicationReminderIfAbsent(
                getNotificationTargets(profile),
                "Đến giờ uống thuốc!",
                String.format("Nhắc nhở: Sắp đến giờ uống %s cho %s (%s).",
                        logItem.getMedication().getMedicineName(),
                        profile.getFullName(),
                        logItem.getMedication().getDosage()),
                logItem.getId());
    }

    private List<User> getNotificationTargets(HealthProfile profile) {
        Family family = profile.getFamily();
        if (family != null) {
            return familyMemberRepository.findAllByFamilyId(family.getId()).stream()
                    .map(FamilyMember::getUser)
                    .collect(Collectors.toList());
        }
        return profile.getUser() == null
                ? Collections.emptyList()
                : Collections.singletonList(profile.getUser());
    }
}
