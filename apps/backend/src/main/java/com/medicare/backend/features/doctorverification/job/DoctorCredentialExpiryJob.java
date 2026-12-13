package com.medicare.backend.features.doctorverification.job;

import com.medicare.backend.features.appointment.entity.Appointment;
import com.medicare.backend.features.appointment.enums.AppointmentStatus;
import com.medicare.backend.features.appointment.repository.AppointmentRepository;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.auth.repository.UserRepository;
import com.medicare.backend.features.booking.entity.BookingRequest;
import com.medicare.backend.features.booking.enums.BookingStatus;
import com.medicare.backend.features.booking.repository.BookingRequestRepository;
import com.medicare.backend.features.doctorverification.entity.DoctorVerification;
import com.medicare.backend.features.doctorverification.entity.DoctorVerificationAudit;
import com.medicare.backend.features.doctorverification.enums.DoctorVerificationDecision;
import com.medicare.backend.features.doctorverification.enums.VerificationStatus;
import com.medicare.backend.features.doctorverification.repository.DoctorVerificationAuditRepository;
import com.medicare.backend.features.doctorverification.repository.DoctorVerificationRepository;
import com.medicare.backend.features.doctorverification.service.DoctorCredentialPolicy;
import com.medicare.backend.features.notification.enums.NotificationType;
import com.medicare.backend.features.notification.service.NotificationService;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class DoctorCredentialExpiryJob {

    private static final String SYSTEM_EXPIRY_METHOD = "SYSTEM_EXPIRY";
    private static final List<BookingStatus> OPEN_BOOKING_STATUSES = List.of(
            BookingStatus.PENDING,
            BookingStatus.APPROVED,
            BookingStatus.ACTIVE,
            BookingStatus.RESTRICTED);

    private final DoctorVerificationRepository doctorVerificationRepository;
    private final DoctorVerificationAuditRepository doctorVerificationAuditRepository;
    private final UserRepository userRepository;
    private final BookingRequestRepository bookingRequestRepository;
    private final AppointmentRepository appointmentRepository;
    private final NotificationService notificationService;

    public DoctorCredentialExpiryJob(
            DoctorVerificationRepository doctorVerificationRepository,
            DoctorVerificationAuditRepository doctorVerificationAuditRepository,
            UserRepository userRepository,
            BookingRequestRepository bookingRequestRepository,
            AppointmentRepository appointmentRepository,
            NotificationService notificationService) {
        this.doctorVerificationRepository = doctorVerificationRepository;
        this.doctorVerificationAuditRepository = doctorVerificationAuditRepository;
        this.userRepository = userRepository;
        this.bookingRequestRepository = bookingRequestRepository;
        this.appointmentRepository = appointmentRepository;
        this.notificationService = notificationService;
    }

    // Daily at 00:05 Vietnam time. The property lets a local QA run fire it more
    // often against a real database; production keeps the default.
    @Scheduled(cron = "${app.doctor-verification.expiry-cron:0 5 0 * * *}", zone = "Asia/Ho_Chi_Minh")
    @Transactional
    public void expirePastCredentials() {
        LocalDate today = LocalDate.now(DoctorCredentialPolicy.BUSINESS_ZONE);
        Instant now = Instant.now();
        List<Long> candidates = doctorVerificationRepository.findExpiredCredentialIds(
                VerificationStatus.APPROVED, today);
        for (Long verificationId : candidates) {
            expireCandidate(verificationId, today, now);
        }
    }

    private void expireCandidate(Long verificationId, LocalDate today, Instant now) {
        DoctorVerification snapshot = doctorVerificationRepository.findById(verificationId).orElse(null);
        if (snapshot == null || snapshot.getUser() == null || snapshot.getUser().getId() == null) {
            return;
        }

        Long doctorId = snapshot.getUser().getId();
        User doctor = userRepository.findAllByIdInOrderByIdAscForUpdate(List.of(doctorId))
                .stream()
                .findFirst()
                .orElse(null);
        if (doctor == null) {
            return;
        }
        DoctorVerification verification = doctorVerificationRepository.findByIdForUpdate(verificationId)
                .orElse(null);
        if (verification == null
                || verification.getUser() == null
                || !Objects.equals(doctorId, verification.getUser().getId())
                || verification.getStatus() != VerificationStatus.APPROVED
                || verification.getCredentialValidUntil() == null
                || !verification.getCredentialValidUntil().isBefore(today)) {
            return;
        }

        // A missing or superseded approval record is a rollout/review case, not
        // a system-created historical decision.
        DoctorVerificationAudit approval = doctorVerificationAuditRepository
                .findFirstByDoctorVerificationIdOrderByDecidedAtDescIdDesc(verificationId)
                .filter(audit -> audit.getDecision() == DoctorVerificationDecision.APPROVED)
                .filter(audit -> "UPLOADED_DOCUMENTS".equals(audit.getReviewMethod()))
                .filter(audit -> audit.getReviewerUserId() != null)
                .filter(audit -> Objects.equals(audit.getCredentialValidUntil(), verification.getCredentialValidUntil()))
                .filter(audit -> !audit.isCredentialNoExpiryConfirmed()
                        && audit.getCredentialNoExpiryReason() == null)
                .filter(audit -> Objects.equals(audit.getEvidenceDocumentUrl(), verification.getDocumentUrl()))
                .filter(audit -> Objects.equals(audit.getEvidenceCertificationNumber(), verification.getCertificationNumber()))
                .filter(audit -> Objects.equals(audit.getEvidenceSpecialty(), verification.getSpecialty()))
                .filter(audit -> Objects.equals(audit.getEvidenceHospitalName(), verification.getHospitalName()))
                .filter(audit -> audit.getVerifiedScope() != null && !audit.getVerifiedScope().isBlank())
                .orElse(null);
        if (approval == null) {
            return;
        }

        verification.setStatus(VerificationStatus.EXPIRED);
        if (doctor.getRole() == Role.DOCTOR) {
            doctor.setRole(Role.USER);
            userRepository.save(doctor);
        }
        doctorVerificationRepository.save(verification);

        doctorVerificationAuditRepository.save(DoctorVerificationAudit.builder()
                .doctorVerificationId(verificationId)
                .decision(DoctorVerificationDecision.EXPIRED)
                .reviewerUserId(null)
                .decidedAt(now)
                .reviewMethod(SYSTEM_EXPIRY_METHOD)
                .evidenceDocumentUrl(verification.getDocumentUrl())
                .evidenceCertificationNumber(verification.getCertificationNumber())
                .evidenceSpecialty(verification.getSpecialty())
                .evidenceHospitalName(verification.getHospitalName())
                .verifiedScope(approval.getVerifiedScope())
                .reviewNotes("Tài liệu hành nghề hết hạn ngày " + verification.getCredentialValidUntil()
                        + " theo ngày Asia/Ho_Chi_Minh.")
                .credentialValidUntil(verification.getCredentialValidUntil())
                .credentialNoExpiryConfirmed(false)
                .credentialNoExpiryReason(null)
                .build());

        cancelFutureOpenCare(doctor, verification, now);
        notificationService.createNotificationForUser(
                doctor,
                "Quyền bác sĩ đã tạm khóa do chứng chỉ hết hạn",
                "Chứng chỉ hành nghề của bạn hết hạn ngày " + verification.getCredentialValidUntil()
                        + ". Quyền bác sĩ đã bị tạm khóa; hồ sơ và lịch sử vẫn được lưu giữ.",
                NotificationType.SYSTEM,
                "DOCTOR_VERIFICATION",
                verificationId);
    }

    private void cancelFutureOpenCare(
            User doctor,
            DoctorVerification verification,
            Instant now) {
        for (BookingRequest booking : bookingRequestRepository.findAllByDoctorIdAndStatusInOrderByIdAsc(
                doctor.getId(), OPEN_BOOKING_STATUSES)) {
            Appointment appointment = booking.getAppointment();
            boolean futureAppointment = appointment != null
                    && appointment.getStatus() == AppointmentStatus.SCHEDULED
                    && appointment.getAppointmentDate() != null
                    && appointment.getAppointmentDate().isAfter(now);
            boolean futureBooking = booking.getScheduledAt() == null || booking.getScheduledAt().isAfter(now);
            boolean futureReschedule = booking.getRescheduleRequestedAt() != null
                    && booking.getRescheduleRequestedAt().isAfter(now);
            if (!futureBooking && !futureAppointment && !futureReschedule) {
                continue;
            }

            booking.setStatus(BookingStatus.CANCELLED);
            booking.setCancellationReason("Doctor credential expired on " + verification.getCredentialValidUntil());
            bookingRequestRepository.save(booking);

            if (futureAppointment) {
                appointment.setStatus(AppointmentStatus.CANCELLED);
                appointmentRepository.save(appointment);
            }

            if (booking.getPatient() != null) {
                notificationService.createNotificationForUser(
                        booking.getPatient(),
                        "Lịch hẹn/tư vấn đã bị hủy",
                        "Lịch hẹn hoặc yêu cầu tư vấn của bạn đã bị hủy do chứng chỉ hành nghề của bác sĩ hết hạn.",
                        NotificationType.APPOINTMENT,
                        "BOOKING_REQUEST",
                        booking.getId());
            }
        }
    }
}
