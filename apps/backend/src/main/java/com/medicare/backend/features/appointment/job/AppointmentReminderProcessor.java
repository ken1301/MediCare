package com.medicare.backend.features.appointment.job;

import com.medicare.backend.features.appointment.entity.Appointment;
import com.medicare.backend.features.appointment.enums.AppointmentStatus;
import com.medicare.backend.features.appointment.repository.AppointmentRepository;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.family.entity.Family;
import com.medicare.backend.features.family.entity.FamilyMember;
import com.medicare.backend.features.family.repository.FamilyMemberRepository;
import com.medicare.backend.features.notification.enums.NotificationType;
import com.medicare.backend.features.notification.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Component
@RequiredArgsConstructor
public class AppointmentReminderProcessor {

    private final AppointmentRepository appointmentRepository;
    private final NotificationService notificationService;
    private final FamilyMemberRepository familyMemberRepository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void process(Long appointmentId) {
        Appointment appointment = appointmentRepository.findByIdForUpdate(appointmentId).orElse(null);
        if (appointment == null
                || Boolean.TRUE.equals(appointment.getReminderSent())
                || appointment.getStatus() != AppointmentStatus.SCHEDULED) {
            return;
        }

        appointment.setReminderSent(true);
        appointmentRepository.saveAndFlush(appointment);

        String title = "Nhắc nhở lịch khám";
        String message = String.format("Bạn có lịch khám cho %s với bác sĩ %s tại %s.",
                appointment.getHealthProfile().getFullName(),
                appointment.getDoctorName() != null ? appointment.getDoctorName() : "chưa rõ",
                appointment.getHospitalName() != null ? appointment.getHospitalName() : "chưa rõ");

        Family family = appointment.getHealthProfile().getFamily();
        if (family != null) {
            List<User> targetUsers = familyMemberRepository.findAllByFamilyIdWithUser(family.getId())
                    .stream().map(FamilyMember::getUser).toList();
            notificationService.createNotificationForUsers(
                    targetUsers, title, message, NotificationType.APPOINTMENT,
                    "APPOINTMENT", appointment.getId());
        } else if (appointment.getHealthProfile().getUser() != null) {
            notificationService.createNotificationForUser(
                    appointment.getHealthProfile().getUser(), title, message,
                    NotificationType.APPOINTMENT, "APPOINTMENT", appointment.getId());
        }
    }
}
