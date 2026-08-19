package com.carenest.backend.features.doctorverification;

import com.carenest.backend.core.exception.BadRequestException;
import com.carenest.backend.core.exception.ResourceNotFoundException;
import com.carenest.backend.features.appointment.entity.Appointment;
import com.carenest.backend.features.appointment.enums.AppointmentStatus;
import com.carenest.backend.features.appointment.repository.AppointmentRepository;
import com.carenest.backend.features.auth.entity.User;
import com.carenest.backend.features.auth.enums.Role;
import com.carenest.backend.features.auth.repository.UserRepository;
import com.carenest.backend.features.booking.entity.BookingRequest;
import com.carenest.backend.features.booking.enums.BookingStatus;
import com.carenest.backend.features.booking.repository.BookingRequestRepository;
import com.carenest.backend.features.community.entity.ChatGroup;
import com.carenest.backend.features.community.entity.SocialGroup;
import com.carenest.backend.features.community.repository.ChatGroupRepository;
import com.carenest.backend.features.community.repository.SocialGroupRepository;
import com.carenest.backend.features.community.repository.GroupPostRepository;
import com.carenest.backend.features.community.repository.UserGroupMembershipRepository;
import com.carenest.backend.features.doctorverification.dto.request.RejectDoctorVerificationRequest;
import com.carenest.backend.features.doctorverification.dto.request.SubmitDoctorVerificationRequest;
import com.carenest.backend.features.doctorverification.dto.response.DoctorVerificationResponse;
import com.carenest.backend.features.doctorverification.entity.DoctorVerification;
import com.carenest.backend.features.doctorverification.enums.VerificationStatus;
import com.carenest.backend.features.doctorverification.repository.DoctorVerificationRepository;
import com.carenest.backend.features.doctorverification.service.impl.DoctorVerificationServiceImpl;
import com.carenest.backend.features.family.util.FamilySecurityUtil;
import com.carenest.backend.features.media.service.MediaService;
import com.carenest.backend.features.notification.enums.NotificationType;
import com.carenest.backend.features.notification.service.NotificationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DoctorVerificationServiceTest {

    @Mock
    private DoctorVerificationRepository doctorVerificationRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private FamilySecurityUtil familySecurityUtil;

    @Mock
    private ChatGroupRepository chatGroupRepository;

    @Mock
    private SocialGroupRepository socialGroupRepository;

    @Mock
    private GroupPostRepository groupPostRepository;

    @Mock
    private UserGroupMembershipRepository membershipRepository;

    @Mock
    private NotificationService notificationService;

    @Mock
    private BookingRequestRepository bookingRequestRepository;

    @Mock
    private AppointmentRepository appointmentRepository;

    @Mock
    private MediaService mediaService;

    @InjectMocks
    private DoctorVerificationServiceImpl doctorVerificationService;

    private User testUser;
    private SubmitDoctorVerificationRequest submitRequest;

    @BeforeEach
    void setUp() {
        testUser = User.builder()
                .email("doctor.test@carenest.com")
                .fullName("Test User")
                .role(Role.USER)
                .build();
        testUser.setId(1L);
        lenient().when(userRepository.findAllByIdInOrderByIdAscForUpdate(List.of(1L)))
                .thenReturn(List.of(testUser));

        submitRequest = new SubmitDoctorVerificationRequest();
        submitRequest.setCertificationNumber("CERT-12345");
        submitRequest.setSpecialty("Pediatrics");
        submitRequest.setHospitalName("CareNest Children Hospital");
        submitRequest.setDocumentUrl("https://carenest.com/docs/cert.pdf");
    }

    @Test
    void submitRequest_shouldCreateNewRequest_whenNoneExists() {
        String canonicalUrl = "http://localhost:8080/media/files/doctor-verifications/1/2026/08/550e8400-e29b-41d4-a716-446655440000.png";
        when(familySecurityUtil.getCurrentUser()).thenReturn(testUser);
        when(doctorVerificationRepository.existsByUserIdAndStatus(1L, VerificationStatus.PENDING)).thenReturn(false);
        when(doctorVerificationRepository.findByUserId(1L)).thenReturn(Optional.empty());
        when(mediaService.bindVerificationDocumentUrl(submitRequest.getDocumentUrl(), 1L, null))
                .thenReturn(canonicalUrl);

        DoctorVerification savedVerification = DoctorVerification.builder()
                .user(testUser)
                .certificationNumber(submitRequest.getCertificationNumber())
                .specialty(submitRequest.getSpecialty())
                .hospitalName(submitRequest.getHospitalName())
                .documentUrl(canonicalUrl)
                .status(VerificationStatus.PENDING)
                .build();
        savedVerification.setId(10L);

        when(doctorVerificationRepository.save(any(DoctorVerification.class))).thenReturn(savedVerification);

        DoctorVerificationResponse response = doctorVerificationService.submitRequest(submitRequest);

        assertNotNull(response);
        assertEquals(10L, response.getId());
        assertEquals(1L, response.getUserId());
        assertEquals("doctor.test@carenest.com", response.getUserEmail());
        assertEquals(VerificationStatus.PENDING, response.getStatus());
        assertEquals(canonicalUrl, response.getDocumentUrl());

        verify(mediaService).bindVerificationDocumentUrl(submitRequest.getDocumentUrl(), 1L, null);
        verify(doctorVerificationRepository).save(any(DoctorVerification.class));
    }

    @Test
    void submitRequest_shouldThrowBadRequest_whenUserIsAlreadyDoctor() {
        testUser.setRole(Role.DOCTOR);
        when(familySecurityUtil.getCurrentUser()).thenReturn(testUser);

        assertThrows(BadRequestException.class, () -> doctorVerificationService.submitRequest(submitRequest));
        verifyNoInteractions(doctorVerificationRepository);
        verifyNoInteractions(mediaService);
    }

    @Test
    void submitRequest_shouldThrowBadRequest_whenRequestIsAlreadyPending() {
        when(familySecurityUtil.getCurrentUser()).thenReturn(testUser);
        when(doctorVerificationRepository.existsByUserIdAndStatus(1L, VerificationStatus.PENDING)).thenReturn(true);

        assertThrows(BadRequestException.class, () -> doctorVerificationService.submitRequest(submitRequest));
        verify(doctorVerificationRepository, never()).save(any());
        verifyNoInteractions(mediaService);
    }

    @Test
    void submitRequest_shouldUpdateExistingRequest_whenStatusIsRejected() {
        String canonicalUrl = "http://localhost:8080/media/files/doctor-verifications/1/2026/08/550e8400-e29b-41d4-a716-446655440000.png";
        when(familySecurityUtil.getCurrentUser()).thenReturn(testUser);
        when(doctorVerificationRepository.existsByUserIdAndStatus(1L, VerificationStatus.PENDING)).thenReturn(false);
        when(mediaService.bindVerificationDocumentUrl(submitRequest.getDocumentUrl(), 1L, "http://old.pdf"))
                .thenReturn(canonicalUrl);

        DoctorVerification existingRejected = DoctorVerification.builder()
                .user(testUser)
                .certificationNumber("OLD-CERT")
                .specialty("General")
                .hospitalName("Old Hospital")
                .documentUrl("http://old.pdf")
                .documentPurgedAt(java.time.Instant.parse("2026-08-01T00:00:00Z"))
                .status(VerificationStatus.REJECTED)
                .rejectionReason("Incomplete paperwork")
                .build();
        existingRejected.setId(10L);

        when(doctorVerificationRepository.findByUserId(1L)).thenReturn(Optional.of(existingRejected));
        when(doctorVerificationRepository.save(any(DoctorVerification.class))).thenAnswer(invocation -> invocation.getArgument(0));

        DoctorVerificationResponse response = doctorVerificationService.submitRequest(submitRequest);

        assertNotNull(response);
        assertEquals(VerificationStatus.PENDING, response.getStatus());
        assertNull(response.getRejectionReason());
        assertEquals("CERT-12345", response.getCertificationNumber());
        assertEquals(canonicalUrl, response.getDocumentUrl());
        assertNull(existingRejected.getDocumentPurgedAt());

        verify(mediaService).bindVerificationDocumentUrl(submitRequest.getDocumentUrl(), 1L, "http://old.pdf");
        verify(doctorVerificationRepository).save(existingRejected);
    }

    @Test
    void submitRequest_usesCanonicalValidatedUrlBeforeMutation() {
        String inputUrl = "https://evil-host.com/media/files/doctor-verifications/1/2026/08/550e8400-e29b-41d4-a716-446655440000.png";
        String canonicalUrl = "http://localhost:8080/media/files/doctor-verifications/1/2026/08/550e8400-e29b-41d4-a716-446655440000.png";
        submitRequest.setDocumentUrl(inputUrl);

        when(familySecurityUtil.getCurrentUser()).thenReturn(testUser);
        when(doctorVerificationRepository.existsByUserIdAndStatus(1L, VerificationStatus.PENDING)).thenReturn(false);
        when(doctorVerificationRepository.findByUserId(1L)).thenReturn(Optional.empty());
        when(mediaService.bindVerificationDocumentUrl(inputUrl, 1L, null)).thenReturn(canonicalUrl);
        when(doctorVerificationRepository.save(any(DoctorVerification.class))).thenAnswer(invocation -> invocation.getArgument(0));

        DoctorVerificationResponse response = doctorVerificationService.submitRequest(submitRequest);

        assertNotNull(response);
        assertEquals(canonicalUrl, response.getDocumentUrl());
        verify(mediaService).bindVerificationDocumentUrl(inputUrl, 1L, null);
        verify(doctorVerificationRepository).save(argThat(v -> canonicalUrl.equals(v.getDocumentUrl())));
    }

    @Test
    void submitRequest_propagatesValidationFailureWithoutRepositorySave() {
        String invalidUrl = "https://evil-host.com/media/files/articles/1/2026/08/file.png";
        submitRequest.setDocumentUrl(invalidUrl);

        DoctorVerification existingRejected = DoctorVerification.builder()
                .user(testUser)
                .certificationNumber("OLD-CERT")
                .specialty("General")
                .hospitalName("Old Hospital")
                .documentUrl("http://old.pdf")
                .status(VerificationStatus.REJECTED)
                .rejectionReason("Incomplete paperwork")
                .build();
        existingRejected.setId(10L);

        when(familySecurityUtil.getCurrentUser()).thenReturn(testUser);
        when(doctorVerificationRepository.existsByUserIdAndStatus(1L, VerificationStatus.PENDING)).thenReturn(false);
        when(doctorVerificationRepository.findByUserId(1L)).thenReturn(Optional.of(existingRejected));
        when(mediaService.bindVerificationDocumentUrl(invalidUrl, 1L, "http://old.pdf"))
                .thenThrow(new BadRequestException("Cấu trúc đường dẫn tài liệu xác thực không hợp lệ"));

        assertThrows(BadRequestException.class, () -> doctorVerificationService.submitRequest(submitRequest));

        // Ensure entity was not modified and repository.save was never called
        assertEquals("OLD-CERT", existingRejected.getCertificationNumber());
        assertEquals("http://old.pdf", existingRejected.getDocumentUrl());
        assertEquals(VerificationStatus.REJECTED, existingRejected.getStatus());
        verify(doctorVerificationRepository, never()).save(any());
    }

    @Test
    void approveRequest_shouldPromoteUserToDoctor_whenPending() {
        DoctorVerification pendingVerification = DoctorVerification.builder()
                .user(testUser)
                .certificationNumber("CERT-12345")
                .specialty("Nhi khoa")
                .status(VerificationStatus.PENDING)
                .build();
        pendingVerification.setId(10L);

        when(doctorVerificationRepository.findById(10L)).thenReturn(Optional.of(pendingVerification));
        when(doctorVerificationRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(pendingVerification));
        when(userRepository.save(any(User.class))).thenReturn(testUser);
        when(chatGroupRepository.findFirstByCategoryIgnoreCaseAndIsPrivateFalse("Nhi khoa")).thenReturn(Optional.empty());
        when(chatGroupRepository.findByLeadDoctorIdAndIsPrivateTrue(1L)).thenReturn(Optional.empty());
        when(chatGroupRepository.save(any(ChatGroup.class))).thenAnswer(invocation -> {
            ChatGroup group = invocation.getArgument(0);
            if (group.getId() == null) {
                group.setId(group.isPrivate() ? 102L : 101L);
            }
            return group;
        });
        when(socialGroupRepository.findFirstByCategoryIgnoreCase("Nhi khoa")).thenReturn(Optional.empty());
        when(socialGroupRepository.save(any(SocialGroup.class))).thenAnswer(invocation -> {
            SocialGroup group = invocation.getArgument(0);
            if (group.getId() == null) {
                group.setId(103L);
            }
            return group;
        });
        when(membershipRepository.findByGroupIdAndUserId(anyLong(), eq(1L))).thenReturn(Optional.empty());
        when(doctorVerificationRepository.save(any(DoctorVerification.class))).thenAnswer(invocation -> invocation.getArgument(0));

        DoctorVerificationResponse response = doctorVerificationService.approveRequest(10L);

        InOrder lockOrder = inOrder(doctorVerificationRepository, userRepository);
        lockOrder.verify(doctorVerificationRepository).findById(10L);
        lockOrder.verify(userRepository).findAllByIdInOrderByIdAscForUpdate(List.of(1L));
        lockOrder.verify(doctorVerificationRepository).findByIdForUpdate(10L);

        assertNotNull(response);
        assertEquals(VerificationStatus.APPROVED, response.getStatus());
        assertEquals(Role.DOCTOR, testUser.getRole());

        verify(userRepository).save(testUser);
        verify(chatGroupRepository, times(2)).save(any(ChatGroup.class));
        verify(membershipRepository, times(2)).save(any());
        verify(doctorVerificationRepository).save(pendingVerification);
        verify(notificationService).createNotificationForUser(
                eq(testUser),
                contains("được duyệt"),
                contains("quyền bác sĩ"),
                eq(NotificationType.SYSTEM),
                eq("DOCTOR_VERIFICATION"),
                eq(10L)
        );
    }

    @Test
    void revokeDoctorRights_shouldRemovePrivateDoctorGroupAndPosts() {
        testUser.setRole(Role.DOCTOR);
        ChatGroup privateGroup = ChatGroup.builder()
                .name("Phòng tư vấn - BS. Test User")
                .isPrivate(true)
                .leadDoctor(testUser)
                .build();
        privateGroup.setId(99L);

        DoctorVerification approvedVerification = DoctorVerification.builder()
                .user(testUser)
                .status(VerificationStatus.APPROVED)
                .build();
        approvedVerification.setId(11L);

        when(userRepository.findAllByIdInOrderByIdAscForUpdate(List.of(1L))).thenReturn(List.of(testUser));
        when(bookingRequestRepository.findAllByDoctorIdAndStatusInOrderByIdAsc(eq(1L), any())).thenReturn(List.of());
        when(userRepository.save(any(User.class))).thenReturn(testUser);
        when(doctorVerificationRepository.findByUserId(1L)).thenReturn(Optional.of(approvedVerification));
        when(doctorVerificationRepository.save(approvedVerification)).thenReturn(approvedVerification);
        when(chatGroupRepository.findByLeadDoctorIdAndIsPrivateTrue(1L)).thenReturn(Optional.of(privateGroup));

        doctorVerificationService.revokeDoctorRights(1L);

        assertEquals(Role.USER, testUser.getRole());
        assertEquals(VerificationStatus.REJECTED, approvedVerification.getStatus());
        assertEquals("Quyền bác sĩ đã bị thu hồi bởi Admin", approvedVerification.getRejectionReason());

        verify(groupPostRepository).clearRepliesByChatGroupId(99L);
        verify(groupPostRepository).deleteAllByChatGroupId(99L);
        verify(membershipRepository).deleteAllByGroupId(99L);
        verify(chatGroupRepository).delete(privateGroup);
        verify(notificationService).createNotificationForUser(
                eq(testUser),
                contains("thu hồi"),
                contains("quản trị viên"),
                eq(NotificationType.SYSTEM),
                eq("DOCTOR_VERIFICATION"),
                eq(approvedVerification.getId())
        );
    }

    @Test
    void revokeDoctorRights_cancelsAllFourOpenStatusesOnlyScheduledAppointmentsAndNotifiesAffectedPatients() {
        testUser.setRole(Role.DOCTOR);
        Long doctorId = 1L;

        User patientA = User.builder().email("patientA@example.com").fullName("Patient A").role(Role.USER).build();
        patientA.setId(100L);
        User patientB = User.builder().email("patientB@example.com").fullName("Patient B").role(Role.USER).build();
        patientB.setId(200L);

        Appointment scheduledAppt = Appointment.builder().status(AppointmentStatus.SCHEDULED).build();
        scheduledAppt.setId(501L);
        Appointment completedAppt = Appointment.builder().status(AppointmentStatus.COMPLETED).build();
        completedAppt.setId(502L);
        Appointment cancelledAppt = Appointment.builder().status(AppointmentStatus.CANCELLED).build();
        cancelledAppt.setId(503L);

        BookingRequest bookingPending = BookingRequest.builder()
                .patient(patientA)
                .doctor(testUser)
                .status(BookingStatus.PENDING)
                .build();
        bookingPending.setId(1001L);

        BookingRequest bookingApproved = BookingRequest.builder()
                .patient(patientA)
                .doctor(testUser)
                .status(BookingStatus.APPROVED)
                .appointment(scheduledAppt)
                .build();
        bookingApproved.setId(1002L);

        BookingRequest bookingActive = BookingRequest.builder()
                .patient(patientB)
                .doctor(testUser)
                .status(BookingStatus.ACTIVE)
                .appointment(completedAppt)
                .build();
        bookingActive.setId(1003L);

        BookingRequest bookingRestricted = BookingRequest.builder()
                .patient(patientB)
                .doctor(testUser)
                .status(BookingStatus.RESTRICTED)
                .appointment(cancelledAppt)
                .build();
        bookingRestricted.setId(1004L);

        List<BookingRequest> openBookings = List.of(bookingPending, bookingApproved, bookingActive, bookingRestricted);

        List<BookingStatus> expectedNonTerminalStatuses = List.of(
                BookingStatus.PENDING,
                BookingStatus.APPROVED,
                BookingStatus.ACTIVE,
                BookingStatus.RESTRICTED
        );

        when(userRepository.findAllByIdInOrderByIdAscForUpdate(List.of(doctorId))).thenReturn(List.of(testUser));
        when(bookingRequestRepository.findAllByDoctorIdAndStatusInOrderByIdAsc(doctorId, expectedNonTerminalStatuses))
                .thenReturn(openBookings);
        when(userRepository.save(any(User.class))).thenReturn(testUser);
        when(doctorVerificationRepository.findByUserId(doctorId)).thenReturn(Optional.empty());
        when(chatGroupRepository.findByLeadDoctorIdAndIsPrivateTrue(doctorId)).thenReturn(Optional.empty());

        doctorVerificationService.revokeDoctorRights(doctorId);

        // 1. All 4 open bookings are CANCELLED with exact cancellation reason
        for (BookingRequest booking : openBookings) {
            assertEquals(BookingStatus.CANCELLED, booking.getStatus());
            assertEquals("Doctor privileges revoked by administrator", booking.getCancellationReason());
            verify(bookingRequestRepository).save(booking);
        }

        // 2. Only SCHEDULED linked appointments are CANCELLED; COMPLETED/CANCELLED are preserved
        assertEquals(AppointmentStatus.CANCELLED, scheduledAppt.getStatus());
        verify(appointmentRepository).save(scheduledAppt);

        assertEquals(AppointmentStatus.COMPLETED, completedAppt.getStatus());
        verify(appointmentRepository, never()).save(completedAppt);

        assertEquals(AppointmentStatus.CANCELLED, cancelledAppt.getStatus());
        verify(appointmentRepository, never()).save(cancelledAppt);

        // 3. Patients are notified exactly once per affected patient
        verify(notificationService, times(1)).createNotificationForUser(
                eq(patientA),
                anyString(),
                anyString(),
                eq(NotificationType.APPOINTMENT),
                eq("BOOKING_REQUEST"),
                anyLong()
        );
        verify(notificationService, times(1)).createNotificationForUser(
                eq(patientB),
                anyString(),
                anyString(),
                eq(NotificationType.APPOINTMENT),
                eq("BOOKING_REQUEST"),
                anyLong()
        );
        verify(notificationService, times(2)).createNotificationForUser(
                any(User.class),
                anyString(),
                anyString(),
                eq(NotificationType.APPOINTMENT),
                eq("BOOKING_REQUEST"),
                anyLong()
        );
    }

    @Test
    void rejectRequest_shouldSaveRejectionReason_whenPending() {
        DoctorVerification pendingVerification = DoctorVerification.builder()
                .user(testUser)
                .certificationNumber("CERT-12345")
                .status(VerificationStatus.PENDING)
                .build();
        pendingVerification.setId(10L);

        RejectDoctorVerificationRequest rejectRequest = new RejectDoctorVerificationRequest();
        rejectRequest.setRejectionReason("Document is unreadable.");

        when(doctorVerificationRepository.findById(10L)).thenReturn(Optional.of(pendingVerification));
        when(doctorVerificationRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(pendingVerification));
        when(doctorVerificationRepository.save(any(DoctorVerification.class))).thenAnswer(invocation -> invocation.getArgument(0));

        DoctorVerificationResponse response = doctorVerificationService.rejectRequest(10L, rejectRequest);

        assertNotNull(response);
        assertEquals(VerificationStatus.REJECTED, response.getStatus());
        assertEquals("Document is unreadable.", response.getRejectionReason());
        assertEquals(Role.USER, testUser.getRole()); // Role unchanged

        verify(doctorVerificationRepository).save(pendingVerification);
        verify(userRepository).findAllByIdInOrderByIdAscForUpdate(List.of(1L));
        verify(notificationService).createNotificationForUser(
                eq(testUser),
                contains("từ chối"),
                contains("Document is unreadable."),
                eq(NotificationType.SYSTEM),
                eq("DOCTOR_VERIFICATION"),
                eq(10L)
        );
    }
}
