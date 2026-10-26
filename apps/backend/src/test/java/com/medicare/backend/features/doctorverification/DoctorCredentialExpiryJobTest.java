package com.medicare.backend.features.doctorverification;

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
import com.medicare.backend.features.doctorverification.job.DoctorCredentialExpiryJob;
import com.medicare.backend.features.doctorverification.repository.DoctorVerificationAuditRepository;
import com.medicare.backend.features.doctorverification.repository.DoctorVerificationRepository;
import com.medicare.backend.features.notification.enums.NotificationType;
import com.medicare.backend.features.notification.service.NotificationService;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DoctorCredentialExpiryJobTest {

    @Mock private DoctorVerificationRepository verificationRepository;
    @Mock private DoctorVerificationAuditRepository auditRepository;
    @Mock private UserRepository userRepository;
    @Mock private BookingRequestRepository bookingRepository;
    @Mock private AppointmentRepository appointmentRepository;
    @Mock private NotificationService notificationService;

    private DoctorCredentialExpiryJob job;
    private User doctor;
    private DoctorVerification verification;
    private DoctorVerificationAudit approval;
    private LocalDate today;

    @BeforeEach
    void setUp() {
        job = new DoctorCredentialExpiryJob(
                verificationRepository, auditRepository, userRepository,
                bookingRepository, appointmentRepository, notificationService);
        today = LocalDate.now(com.medicare.backend.features.doctorverification.service.DoctorCredentialPolicy.BUSINESS_ZONE);
        doctor = User.builder()
                .email("doctor@example.com")
                .fullName("Doctor")
                .role(Role.DOCTOR)
                .isActive(true)
                .build();
        doctor.setId(7L);
        verification = DoctorVerification.builder()
                .user(doctor)
                .certificationNumber("CERT-7")
                .specialty("Pediatrics")
                .hospitalName("City Clinic")
                .documentUrl("/media/doctor-certificate.pdf")
                .status(VerificationStatus.APPROVED)
                .credentialValidUntil(today.minusDays(1))
                .build();
        verification.setId(70L);
        approval = DoctorVerificationAudit.builder()
                .doctorVerificationId(70L)
                .decision(DoctorVerificationDecision.APPROVED)
                .reviewerUserId(99L)
                .reviewMethod("UPLOADED_DOCUMENTS")
                .evidenceDocumentUrl(verification.getDocumentUrl())
                .evidenceCertificationNumber(verification.getCertificationNumber())
                .evidenceSpecialty(verification.getSpecialty())
                .evidenceHospitalName(verification.getHospitalName())
                .verifiedScope("Pediatrics")
                .credentialValidUntil(verification.getCredentialValidUntil())
                .credentialNoExpiryConfirmed(false)
                .build();

        when(verificationRepository.findExpiredCredentialIds(eq(VerificationStatus.APPROVED), any(LocalDate.class)))
                .thenReturn(List.of(70L));
        when(verificationRepository.findById(70L)).thenReturn(Optional.of(verification));
        when(userRepository.findAllByIdInOrderByIdAscForUpdate(List.of(7L))).thenReturn(List.of(doctor));
        when(verificationRepository.findByIdForUpdate(70L)).thenReturn(Optional.of(verification));
    }

    @Test
    void expiresAndDemotesOnceCancelsFutureCareAndNotifiesBothParties() {
        User patient = User.builder()
                .email("patient@example.com")
                .fullName("Patient")
                .role(Role.USER)
                .build();
        patient.setId(8L);
        Appointment appointment = Appointment.builder()
                .appointmentDate(Instant.now().plusSeconds(3600))
                .status(AppointmentStatus.SCHEDULED)
                .build();
        appointment.setId(80L);
        BookingRequest booking = BookingRequest.builder()
                .patient(patient)
                .doctor(doctor)
                .status(BookingStatus.APPROVED)
                .scheduledAt(Instant.now().plusSeconds(3600))
                .appointment(appointment)
                .build();
        booking.setId(81L);

        when(auditRepository.findFirstByDoctorVerificationIdOrderByDecidedAtDescIdDesc(70L))
                .thenReturn(Optional.of(approval));
        when(bookingRepository.findAllByDoctorIdAndStatusInOrderByIdAsc(eq(7L), any()))
                .thenReturn(List.of(booking));

        job.expirePastCredentials();
        job.expirePastCredentials();

        assertEquals(VerificationStatus.EXPIRED, verification.getStatus());
        assertEquals(Role.USER, doctor.getRole());
        assertEquals(BookingStatus.CANCELLED, booking.getStatus());
        assertEquals(AppointmentStatus.CANCELLED, appointment.getStatus());
        verify(bookingRepository).save(booking);
        verify(appointmentRepository).save(appointment);

        ArgumentCaptor<DoctorVerificationAudit> auditCaptor =
                ArgumentCaptor.forClass(DoctorVerificationAudit.class);
        verify(auditRepository, times(1)).save(auditCaptor.capture());
        DoctorVerificationAudit expiry = auditCaptor.getValue();
        assertEquals(DoctorVerificationDecision.EXPIRED, expiry.getDecision());
        assertNull(expiry.getReviewerUserId());
        assertEquals("SYSTEM_EXPIRY", expiry.getReviewMethod());

        verify(notificationService).createNotificationForUser(
                eq(patient), eq("Lịch hẹn/tư vấn đã bị hủy"), any(),
                eq(NotificationType.APPOINTMENT), eq("BOOKING_REQUEST"), eq(81L));
        verify(notificationService).createNotificationForUser(
                eq(doctor), eq("Quyền bác sĩ đã tạm khóa do chứng chỉ hết hạn"), any(),
                eq(NotificationType.SYSTEM), eq("DOCTOR_VERIFICATION"), eq(70L));
    }

    @Test
    void missingLatestApprovalAuditIsLeftForAdminReviewWithoutSyntheticExpiryAudit() {
        when(auditRepository.findFirstByDoctorVerificationIdOrderByDecidedAtDescIdDesc(70L))
                .thenReturn(Optional.empty());

        job.expirePastCredentials();

        assertEquals(VerificationStatus.APPROVED, verification.getStatus());
        assertEquals(Role.DOCTOR, doctor.getRole());
        verify(auditRepository, never()).save(any(DoctorVerificationAudit.class));
        verify(notificationService, never()).createNotificationForUser(
                any(), any(), any(), any(), any(), any());
    }
}
