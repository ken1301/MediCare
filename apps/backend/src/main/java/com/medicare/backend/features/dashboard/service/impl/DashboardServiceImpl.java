package com.medicare.backend.features.dashboard.service.impl;

import com.medicare.backend.core.exception.ResourceNotFoundException;
import com.medicare.backend.features.dashboard.dto.response.DashboardResponse;
import com.medicare.backend.features.dashboard.dto.response.DashboardTask;
import com.medicare.backend.features.dashboard.service.DashboardService;
import com.medicare.backend.features.family.repository.FamilyMemberRepository;
import com.medicare.backend.features.family.util.FamilySecurityUtil;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import com.medicare.backend.features.healthprofile.repository.HealthProfileRepository;
import com.medicare.backend.features.medication.entity.Medication;
import com.medicare.backend.features.medication.entity.MedicationLog;
import com.medicare.backend.features.medication.enums.MedicationLogStatus;
import com.medicare.backend.features.medication.enums.MedicineUnit;
import com.medicare.backend.features.medication.repository.MedicationLogRepository;
import com.medicare.backend.features.notification.repository.NotificationRepository;
import com.medicare.backend.features.vaccination.entity.VaccinationDose;
import com.medicare.backend.features.vaccination.enums.DoseStatus;
import com.medicare.backend.features.vaccination.repository.VaccinationDoseRepository;
import com.medicare.backend.features.appointment.entity.Appointment;
import com.medicare.backend.features.appointment.enums.AppointmentStatus;
import com.medicare.backend.features.appointment.repository.AppointmentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.cache.annotation.Cacheable;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class DashboardServiceImpl implements DashboardService {

    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final MedicationLogRepository medicationLogRepository;
    private final VaccinationDoseRepository vaccinationDoseRepository;
    private final NotificationRepository notificationRepository;
    private final AppointmentRepository appointmentRepository;
    private final FamilySecurityUtil familySecurityUtil;
    private final HealthProfileRepository healthProfileRepository;
    private final FamilyMemberRepository familyMemberRepository;

    @Override
    @Transactional(readOnly = true)
    public DashboardResponse getDashboardOverview(Long familyId, Long profileId) {
        var currentUser = familySecurityUtil.getCurrentUser();
        Long userId = currentUser.getId();

        if (profileId != null) {
            Long requestedProfileId = profileId;
            HealthProfile profile = healthProfileRepository.findByIdAndDeletedAtIsNull(requestedProfileId)
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "HealthProfile", "id", requestedProfileId.toString()));

            if (familyId != null) {
                familySecurityUtil.checkCanReadHealthProfileInFamily(profile, familyId, currentUser);
            } else {
                familySecurityUtil.checkCanReadHealthProfile(profile, currentUser);
            }

            if (profile.getFamily() != null) {
                if (familyId != null && !profile.getFamily().getId().equals(familyId)) {
                    throw new AccessDeniedException("Hồ sơ sức khỏe không thuộc gia đình này");
                }
            } else if (familyId != null && profile.getFamily() == null) {
                if (profile.getUser() == null) {
                    throw new AccessDeniedException("Hồ sơ không hợp lệ");
                }

                boolean ownerBelongsToFamily = familyMemberRepository.existsByFamilyIdAndUserId(
                        familyId, profile.getUser().getId());
                if (!ownerBelongsToFamily) {
                    throw new AccessDeniedException("Hồ sơ sức khỏe không thuộc gia đình này");
                }
            }
        } else if (familyId != null) {
            familySecurityUtil.checkUserBelongsToFamily(familyId);
        } else {
            HealthProfile personalProfile = healthProfileRepository
                    .findFirstByUserIdAndFamilyIsNullAndIsChildFalseAndDeletedAtIsNull(userId)
                    .orElse(null);

            if (personalProfile != null) {
                profileId = personalProfile.getId();
            } else {
                return DashboardResponse.builder()
                        .unreadNotifications(0L)
                        .todayTasks(new ArrayList<>())
                        .tomorrowTasks(new ArrayList<>())
                        .build();
            }
        }

        // 2. Tính toán startOfDay, endOfDay, endOfTomorrow (Instant)
        ZoneId zoneId = BUSINESS_ZONE;
        ZonedDateTime now = ZonedDateTime.now(zoneId);
        LocalDate today = now.toLocalDate();
        Instant startOfDay = today.atStartOfDay(zoneId).toInstant();
        Instant endOfDay = today.plusDays(1).atStartOfDay(zoneId).toInstant();
        Instant endOfTomorrow = today.plusDays(2).atStartOfDay(zoneId).toInstant();

        // 3. Tính toán khoảng ngày cho Tiêm chủng: [Hôm nay, Ngày mai] (LocalDate)
        LocalDate tomorrowDate = today.plusDays(1);

        // 4. Query Medication Logs
        List<MedicationLog> pendingMedications;
        if (profileId != null) {
            pendingMedications = medicationLogRepository.findPendingTasksForProfileToday(
                    profileId, MedicationLogStatus.PENDING, startOfDay, endOfTomorrow);
        } else {
            pendingMedications = medicationLogRepository.findPendingTasksForFamilyToday(
                    familyId, MedicationLogStatus.PENDING, startOfDay, endOfTomorrow);
        }

        // 5. Query Vaccination Doses trong hôm nay và ngày mai
        List<VaccinationDose> upcomingVaccines;
        if (profileId != null) {
            upcomingVaccines = vaccinationDoseRepository.findUpcomingDosesForProfileBetween(
                    profileId, DoseStatus.PENDING, today, tomorrowDate);
        } else {
            upcomingVaccines = vaccinationDoseRepository.findUpcomingDosesForFamilyBetween(
                    familyId, DoseStatus.PENDING, today, tomorrowDate);
        }

        // 6. Query Appointments trong ngày hôm nay và ngày mai
        List<Appointment> todayAppointments;
        if (profileId != null) {
            todayAppointments = appointmentRepository.findScheduledAppointmentsForProfileToday(
                    profileId, AppointmentStatus.SCHEDULED, startOfDay, endOfTomorrow);
        } else {
            todayAppointments = appointmentRepository.findScheduledAppointmentsForFamilyToday(
                    familyId, AppointmentStatus.SCHEDULED, startOfDay, endOfTomorrow);
        }

        // 7. Query count notifications chưa đọc
        long unreadCount = notificationRepository.countUnreadNotifications(userId);

        // 8. Map dữ liệu vào list chung
        List<DashboardTask> todayTasksList = new ArrayList<>();
        List<DashboardTask> tomorrowTasksList = new ArrayList<>();

        // Map Thuốc
        for (MedicationLog logItem : pendingMedications) {
            DashboardTask task = DashboardTask.builder()
                    .type("MEDICATION")
                    .title(logItem.getMedication().getMedicineName())
                    .time(logItem.getScheduledTime().toString())
                    .memberName(logItem.getMedication().getHealthProfile().getFullName())
                    .referenceId(logItem.getId())
                    .profileId(logItem.getMedication().getHealthProfile().getId())
                    .subtitle(doseText(logItem.getMedication()))
                    .build();
            if (logItem.getScheduledTime().isBefore(endOfDay)) {
                todayTasksList.add(task);
            } else {
                tomorrowTasksList.add(task);
            }
        }

        // Map Tiêm chủng với tag nhắc nhở "⏳ Ngày mai" hoặc "⏳ Hôm nay"
        for (VaccinationDose dose : upcomingVaccines) {
            long daysBetween = ChronoUnit.DAYS.between(today, dose.getScheduledDate());
            String subtitle = (daysBetween == 1) ? "⏳ Ngày mai" : "⏳ Hôm nay";

            DashboardTask task = DashboardTask.builder()
                    .type("VACCINATION")
                    .title(dose.getVaccinationRecord().getVaccineName() + " (Mũi " + dose.getDoseNumber() + ")")
                    .time(dose.getScheduledDate().atStartOfDay(zoneId).toInstant().toString())
                    .memberName(dose.getVaccinationRecord().getHealthProfile().getFullName())
                    .referenceId(dose.getId())
                    .profileId(dose.getVaccinationRecord().getHealthProfile().getId())
                    .subtitle(subtitle)
                    .build();
            if (daysBetween == 0) {
                todayTasksList.add(task);
            } else {
                tomorrowTasksList.add(task);
            }
        }

        // Map Lịch khám
        for (Appointment app : todayAppointments) {
            String hospitalInfo = app.getHospitalName() != null ? " tại " + app.getHospitalName() : "";
            if (!app.getAppointmentDate().isBefore(endOfTomorrow)) {
                continue;
            }
            boolean isToday = app.getAppointmentDate().isBefore(endOfDay);
            String subtitle = isToday ? "🏥 Hôm nay" : "🏥 Ngày mai";

            DashboardTask task = DashboardTask.builder()
                    .type("APPOINTMENT")
                    .title("Lịch khám bác sĩ " + (app.getDoctorName() != null ? app.getDoctorName() : "") + hospitalInfo)
                    .time(app.getAppointmentDate().toString())
                    .memberName(app.getHealthProfile().getFullName())
                    .referenceId(app.getId())
                    .profileId(app.getHealthProfile().getId())
                    .subtitle(subtitle)
                    .build();
            if (isToday) {
                todayTasksList.add(task);
            } else {
                tomorrowTasksList.add(task);
            }
        }

        // Sắp xếp các tasks theo thời gian
        todayTasksList.sort(Comparator.comparing(DashboardTask::getTime));
        tomorrowTasksList.sort(Comparator.comparing(DashboardTask::getTime));

        return DashboardResponse.builder()
                .unreadNotifications(unreadCount)
                .todayTasks(todayTasksList)
                .tomorrowTasks(tomorrowTasksList)
                .build();
    }

    /** The written dose, else the counted one ("2,5 ml"); null when neither says how much. */
    private static String doseText(Medication medication) {
        String written = medication.getDosage();
        if (written != null && !written.isBlank()) {
            return written.trim();
        }
        String unit = unitLabel(medication.getDoseUnit());
        if (medication.getDoseQuantity() == null || unit == null) {
            return null;
        }
        String quantity = medication.getDoseQuantity().stripTrailingZeros().toPlainString();
        return quantity.replace('.', ',') + " " + unit;
    }

    private static String unitLabel(MedicineUnit unit) {
        if (unit == null) {
            return null;
        }
        return switch (unit) {
            case TABLET -> "viên";
            case CAPSULE -> "viên nang";
            case ML -> "ml";
            case MG -> "mg";
            case G -> "g";
            case DROP -> "giọt";
            case PUFF -> "nhát xịt";
            case SACHET -> "gói";
            case PIECE -> "miếng";
            case VIAL -> "lọ";
            case AMPOULE -> "ống";
            case TUBE -> "tuýp";
            case SPRAY -> "lần xịt";
            case PATCH -> "miếng dán";
            case BOTTLE -> "chai";
            case DOSE -> "liều";
            case OTHER -> null;
        };
    }
}
