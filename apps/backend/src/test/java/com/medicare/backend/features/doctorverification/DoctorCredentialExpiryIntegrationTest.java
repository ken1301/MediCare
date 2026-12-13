package com.medicare.backend.features.doctorverification;

import com.medicare.backend.features.appointment.entity.Appointment;
import com.medicare.backend.features.appointment.enums.AppointmentStatus;
import com.medicare.backend.features.appointment.repository.AppointmentRepository;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.AuthProvider;
import com.medicare.backend.features.auth.enums.Gender;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.auth.repository.UserRepository;
import com.medicare.backend.features.booking.entity.BookingRequest;
import com.medicare.backend.features.booking.enums.BookingRequestType;
import com.medicare.backend.features.booking.enums.BookingStatus;
import com.medicare.backend.features.booking.repository.BookingRequestRepository;
import com.medicare.backend.features.doctorverification.entity.DoctorVerification;
import com.medicare.backend.features.doctorverification.entity.DoctorVerificationAudit;
import com.medicare.backend.features.doctorverification.enums.DoctorVerificationDecision;
import com.medicare.backend.features.doctorverification.enums.VerificationStatus;
import com.medicare.backend.features.doctorverification.job.DoctorCredentialExpiryJob;
import com.medicare.backend.features.doctorverification.repository.DoctorVerificationAuditRepository;
import com.medicare.backend.features.doctorverification.repository.DoctorVerificationRepository;
import com.medicare.backend.features.doctorverification.service.DoctorCredentialPolicy;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import com.medicare.backend.features.healthprofile.repository.HealthProfileRepository;
import com.medicare.backend.features.notification.entity.Notification;
import com.medicare.backend.features.notification.enums.NotificationType;
import com.medicare.backend.features.notification.repository.NotificationRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:doctor-credential-expiry;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
        "spring.flyway.enabled=false",
        "spring.data.redis.repositories.enabled=false",
        "spring.cache.type=none",
        "app.jwt.secret=test-secret-that-is-long-enough-for-hmac-signing"
})
class DoctorCredentialExpiryIntegrationTest {

    @Autowired private UserRepository userRepository;
    @Autowired private HealthProfileRepository healthProfileRepository;
    @Autowired private AppointmentRepository appointmentRepository;
    @Autowired private BookingRequestRepository bookingRequestRepository;
    @Autowired private DoctorVerificationRepository verificationRepository;
    @Autowired private DoctorVerificationAuditRepository auditRepository;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private DoctorCredentialExpiryJob expiryJob;

    @Test
    void expiresCredentialCancelsFutureCareAndRescheduleButPreservesCompletedHistoryIdempotently() {
        LocalDate today = LocalDate.now(DoctorCredentialPolicy.BUSINESS_ZONE);
        Instant now = Instant.now();
        User doctor = userRepository.saveAndFlush(user("expiry-doctor@example.test", "Synthetic doctor", Role.DOCTOR));
        User patient = userRepository.saveAndFlush(user("expiry-patient@example.test", "Synthetic caregiver", Role.USER));
        HealthProfile profile = healthProfileRepository.saveAndFlush(HealthProfile.builder()
                .user(patient)
                .fullName("Synthetic dependent")
                .gender(Gender.OTHER)
                .isChild(true)
                .build());

        Appointment futureAppointment = appointmentRepository.saveAndFlush(Appointment.builder()
                .healthProfile(profile)
                .doctorName(doctor.getFullName())
                .hospitalName("Synthetic clinic")
                .appointmentDate(now.plusSeconds(86_400))
                .status(AppointmentStatus.SCHEDULED)
                .notes("Synthetic future appointment")
                .build());
        BookingRequest futureBooking = bookingRequestRepository.saveAndFlush(BookingRequest.builder()
                .patient(patient)
                .doctor(doctor)
                .healthProfile(profile)
                .requestType(BookingRequestType.OFFLINE_CLINIC)
                .status(BookingStatus.APPROVED)
                .note("Synthetic linked future booking")
                .scheduledAt(futureAppointment.getAppointmentDate())
                .appointment(futureAppointment)
                .build());

        Instant proposedRescheduleAt = now.plusSeconds(172_800);
        BookingRequest rescheduleBooking = bookingRequestRepository.saveAndFlush(BookingRequest.builder()
                .patient(patient)
                .doctor(doctor)
                .healthProfile(profile)
                .requestType(BookingRequestType.ONLINE_CHAT)
                .status(BookingStatus.APPROVED)
                .note("Synthetic pending reschedule")
                .scheduledAt(now.minusSeconds(86_400))
                .rescheduleRequestedAt(proposedRescheduleAt)
                .build());

        Appointment completedAppointment = appointmentRepository.saveAndFlush(Appointment.builder()
                .healthProfile(profile)
                .doctorName(doctor.getFullName())
                .hospitalName("Synthetic clinic")
                .appointmentDate(now.minusSeconds(172_800))
                .status(AppointmentStatus.COMPLETED)
                .notes("Synthetic completed history")
                .resultNotes("Synthetic result retained")
                .build());
        BookingRequest completedBooking = bookingRequestRepository.saveAndFlush(BookingRequest.builder()
                .patient(patient)
                .doctor(doctor)
                .healthProfile(profile)
                .requestType(BookingRequestType.OFFLINE_CLINIC)
                .status(BookingStatus.COMPLETED)
                .note("Synthetic completed history")
                .scheduledAt(completedAppointment.getAppointmentDate())
                .appointment(completedAppointment)
                .build());

        String documentUrl = "/synthetic/doctor-verifications/expiry-certificate.pdf";
        String certificationNumber = "SYNTH-EXPIRY-001";
        DoctorVerification verification = verificationRepository.saveAndFlush(DoctorVerification.builder()
                .user(doctor)
                .certificationNumber(certificationNumber)
                .specialty("Synthetic pediatrics")
                .hospitalName("Synthetic clinic")
                .documentUrl(documentUrl)
                .credentialValidUntil(today.minusDays(1))
                .credentialNoExpiryConfirmed(false)
                .status(VerificationStatus.APPROVED)
                .build());
        auditRepository.saveAndFlush(DoctorVerificationAudit.builder()
                .doctorVerificationId(verification.getId())
                .decision(DoctorVerificationDecision.APPROVED)
                .reviewerUserId(doctor.getId())
                .decidedAt(now.minusSeconds(60))
                .reviewMethod("UPLOADED_DOCUMENTS")
                .evidenceDocumentUrl(documentUrl)
                .evidenceCertificationNumber(certificationNumber)
                .evidenceSpecialty("Synthetic pediatrics")
                .evidenceHospitalName("Synthetic clinic")
                .verifiedScope("Synthetic pediatrics")
                .reviewNotes("Synthetic approval evidence")
                .credentialValidUntil(today.minusDays(1))
                .credentialNoExpiryConfirmed(false)
                .build());

        expiryJob.expirePastCredentials();
        expiryJob.expirePastCredentials();

        User savedDoctor = userRepository.findById(doctor.getId()).orElseThrow();
        DoctorVerification savedVerification = verificationRepository.findById(verification.getId()).orElseThrow();
        BookingRequest savedFutureBooking = bookingRequestRepository.findById(futureBooking.getId()).orElseThrow();
        BookingRequest savedRescheduleBooking = bookingRequestRepository.findById(rescheduleBooking.getId()).orElseThrow();
        BookingRequest savedCompletedBooking = bookingRequestRepository.findById(completedBooking.getId()).orElseThrow();
        Appointment savedFutureAppointment = appointmentRepository.findById(futureAppointment.getId()).orElseThrow();
        Appointment savedCompletedAppointment = appointmentRepository.findById(completedAppointment.getId()).orElseThrow();

        assertThat(savedDoctor.getRole()).isEqualTo(Role.USER);
        assertThat(savedVerification.getStatus()).isEqualTo(VerificationStatus.EXPIRED);
        assertThat(savedFutureBooking.getStatus()).isEqualTo(BookingStatus.CANCELLED);
        assertThat(savedFutureBooking.getCancellationReason()).contains("credential expired");
        assertThat(savedFutureAppointment.getStatus()).isEqualTo(AppointmentStatus.CANCELLED);
        assertThat(savedRescheduleBooking.getStatus()).isEqualTo(BookingStatus.CANCELLED);
        assertThat(savedRescheduleBooking.getRescheduleRequestedAt()).isNull();
        assertThat(savedCompletedBooking.getStatus()).isEqualTo(BookingStatus.COMPLETED);
        assertThat(savedCompletedAppointment.getStatus()).isEqualTo(AppointmentStatus.COMPLETED);
        assertThat(savedCompletedAppointment.getResultNotes()).isEqualTo("Synthetic result retained");

        List<DoctorVerificationAudit> audits = auditRepository.findAll().stream()
                .filter(audit -> audit.getDoctorVerificationId().equals(verification.getId()))
                .toList();
        assertThat(audits).hasSize(2);
        assertThat(audits).filteredOn(audit -> audit.getDecision() == DoctorVerificationDecision.EXPIRED)
                .singleElement()
                .satisfies(audit -> {
                    assertThat(audit.getReviewerUserId()).isNull();
                    assertThat(audit.getReviewMethod()).isEqualTo("SYSTEM_EXPIRY");
                    assertThat(audit.getCredentialValidUntil()).isEqualTo(today.minusDays(1));
                });

        List<Notification> notifications = notificationRepository.findAll();
        assertThat(notifications).hasSize(3);
        assertThat(notifications).filteredOn(notification -> notification.getUser().getId().equals(doctor.getId()))
                .singleElement()
                .satisfies(notification -> {
                    assertThat(notification.getType()).isEqualTo(NotificationType.SYSTEM);
                    assertThat(notification.getReferenceType()).isEqualTo("DOCTOR_VERIFICATION");
                    assertThat(notification.getReferenceId()).isEqualTo(verification.getId());
                });
        assertThat(notifications).filteredOn(notification ->
                        notification.getReferenceType().equals("BOOKING_REQUEST"))
                .extracting(Notification::getReferenceId)
                .containsExactlyInAnyOrder(futureBooking.getId(), rescheduleBooking.getId());
    }

    private static User user(String email, String fullName, Role role) {
        return User.builder()
                .email(email)
                .passwordHash("synthetic-test-hash")
                .fullName(fullName)
                .gender(Gender.OTHER)
                .role(role)
                .authProvider(AuthProvider.LOCAL)
                .isVerified(true)
                .isActive(true)
                .build();
    }
}
