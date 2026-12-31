package com.medicare.backend.features.medication.job;

import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.family.entity.Family;
import com.medicare.backend.features.family.entity.FamilyMember;
import com.medicare.backend.features.family.repository.FamilyMemberRepository;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import com.medicare.backend.features.medication.entity.MedicationLog;
import com.medicare.backend.features.medication.enums.MedicationLogStatus;
import com.medicare.backend.features.medication.repository.MedicationLogRepository;
import com.medicare.backend.features.notification.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class MedicationReminderProcessor {

    private static final DateTimeFormatter DOSE_TIME =
            DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.of("Asia/Ho_Chi_Minh"));

    private final MedicationLogRepository medicationLogRepository;
    private final FamilyMemberRepository familyMemberRepository;
    private final NotificationService notificationService;

    /** Sends one reminder for all medicines due together with this dose. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void process(Long logId) {
        List<MedicationLog> group = medicationLogRepository
                .findReminderGroupForUpdate(logId, MedicationLogStatus.PENDING);
        if (group.isEmpty()) {
            return;
        }

        group.forEach(logItem -> logItem.setIsNotified(true));
        medicationLogRepository.saveAllAndFlush(group);

        MedicationLog first = group.get(0);
        // No person or medicine name here: the title can be read without opening the schedule.
        notificationService.createMedicationReminderIfAbsent(
                getNotificationTargets(first.getMedication().getHealthProfile()),
                "Đến giờ uống thuốc · %d thuốc lúc %s".formatted(
                        group.size(), DOSE_TIME.format(first.getScheduledTime())),
                "Mở lịch uống thuốc để xem chi tiết.",
                first.getId());
    }

    private List<User> getNotificationTargets(HealthProfile profile) {
        Family family = profile.getFamily();
        if (family != null) {
            return familyMemberRepository.findAllByFamilyIdWithUser(family.getId()).stream()
                    .map(FamilyMember::getUser)
                    .collect(Collectors.toList());
        }
        return profile.getUser() == null
                ? Collections.emptyList()
                : Collections.singletonList(profile.getUser());
    }
}
