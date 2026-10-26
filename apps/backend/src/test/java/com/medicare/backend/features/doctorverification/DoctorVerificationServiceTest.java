package com.medicare.backend.features.doctorverification;

import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.core.exception.ResourceNotFoundException;
import com.medicare.backend.features.appointment.entity.Appointment;
import com.medicare.backend.features.appointment.enums.AppointmentStatus;
import com.medicare.backend.features.appointment.repository.AppointmentRepository;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.auth.repository.UserRepository;
import com.medicare.backend.features.booking.entity.BookingRequest;
import com.medicare.backend.features.booking.enums.BookingStatus;
import com.medicare.backend.features.booking.repository.BookingRequestRepository;
import com.medicare.backend.features.community.entity.ChatGroup;
import com.medicare.backend.features.community.entity.SocialGroup;
import com.medicare.backend.features.community.repository.ChatGroupRepository;
import com.medicare.backend.features.community.repository.SocialGroupRepository;
import com.medicare.backend.features.community.repository.GroupPostRepository;
import com.medicare.backend.features.community.repository.UserGroupMembershipRepository;
import com.medicare.backend.features.doctorverification.dto.request.RejectDoctorVerificationRequest;
import com.medicare.backend.features.doctorverification.dto.request.ApproveDoctorVerificationRequest;
import com.medicare.backend.features.doctorverification.dto.request.SubmitDoctorVerificationRequest;
import com.medicare.backend.features.doctorverification.dto.response.DoctorSummaryResponse;
import com.medicare.backend.features.doctorverification.dto.response.DoctorVerificationResponse;
import com.medicare.backend.features.doctorverification.dto.response.DoctorVerificationReviewAuditResponse;
import com.medicare.backend.features.doctorverification.entity.DoctorVerification;
import com.medicare.backend.features.doctorverification.entity.DoctorVerificationAudit;
import com.medicare.backend.features.doctorverification.enums.DoctorVerificationDecision;
import com.medicare.backend.features.doctorverification.enums.VerificationStatus;
import com.medicare.backend.features.doctorverification.repository.DoctorVerificationRepository;
import com.medicare.backend.features.doctorverification.repository.DoctorVerificationAuditRepository;
import com.medicare.backend.features.doctorverification.service.DoctorCredentialPolicy;
import com.medicare.backend.features.doctorverification.service.impl.DoctorVerificationServiceImpl;
import com.medicare.backend.features.family.util.FamilySecurityUtil;
import com.medicare.backend.features.media.service.MediaService;
import com.medicare.backend.features.notification.enums.NotificationType;
import com.medicare.backend.features.notification.service.NotificationService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DoctorVerificationServiceTest {

    @Mock
    private DoctorVerificationRepository doctorVerificationRepository;

    @Mock
    private DoctorVerificationAuditRepository doctorVerificationAuditRepository;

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
    private User adminReviewer;
    private SubmitDoctorVerificationRequest submitRequest;

    @BeforeEach
    void setUp() {
        testUser = User.builder()
                .email("doctor.test@medicare.com")
                .fullName("Test User")
                .role(Role.USER)
                .build();
        testUser.setId(1L);
        adminReviewer = User.builder()
                .email("admin@medicare.com")
                .fullName("Admin Reviewer")
                .role(Role.ADMIN)
                .build();
        adminReviewer.setId(99L);
        lenient().when(familySecurityUtil.getCurrentUser()).thenReturn(adminReviewer);
        lenient().when(userRepository.findAllByIdInOrderByIdAscForUpdate(List.of(1L)))
                .thenReturn(List.of(testUser));

        submitRequest = new SubmitDoctorVerificationRequest();
        submitRequest.setCertificationNumber("CERT-12345");
        submitRequest.setSpecialty("Pediatrics");
        submitRequest.setHospitalName("MediCare Children Hospital");
        submitRequest.setDocumentUrl("https://medicare.com/docs/cert.pdf");
    }

    @Test
    void getAllDoctors_usesOneBatchVerificationLookupAndPreservesDoctorOrder() {
        User secondDoctor = User.builder()
                .email("second.doctor@medicare.com")
                .fullName("Second Doctor")
                .role(Role.DOCTOR)
                .build();
        secondDoctor.setId(2L);
        testUser.setRole(Role.DOCTOR);

        DoctorVerification verification = DoctorVerification.builder()
                .user(testUser)
                .certificationNumber("CERT-12345")
                .specialty("Pediatrics")
                .hospitalName("MediCare Children Hospital")
                .status(VerificationStatus.APPROVED)
                .build();

        when(userRepository.findAllByRoleOrderByCreatedAtDesc(Role.DOCTOR))
                .thenReturn(List.of(testUser, secondDoctor));
        when(doctorVerificationRepository.findAllByUserIdIn(List.of(1L, 2L)))
                .thenReturn(List.of(verification));

        List<DoctorSummaryResponse> result = doctorVerificationService.getAllDoctors();

        assertEquals(2, result.size());
        assertEquals(1L, result.get(0).getId());
        assertEquals("Pediatrics", result.get(0).getSpecialty());
        assertEquals(2L, result.get(1).getId());
        assertNull(result.get(1).getSpecialty());
        verify(doctorVerificationRepository).findAllByUserIdIn(List.of(1L, 2L));
        verify(doctorVerificationRepository, never()).findByUserId(anyLong());
    }
    @Test
    void submitRequest_shouldCreateNewRequest_whenNoneExists() {
        String canonicalUrl = "http://localhost:8080/media/files/doctor-verifications/1/2026/08/550e8400-e29b-41d4-a716-446655440000.png";
        when(familySecurityUtil.getCurrentUser()).thenReturn(testUser);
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
        assertEquals("doctor.test@medicare.com", response.getUserEmail());
        assertEquals(VerificationStatus.PENDING, response.getStatus());
        assertEquals(canonicalUrl, response.getDocumentUrl());

        verify(mediaService).bindVerificationDocumentUrl(submitRequest.getDocumentUrl(), 1L, null);
        verify(doctorVerificationRepository).save(any(DoctorVerification.class));
    }

    @Test
    void getPendingRequestsPage_preservesPageMetadata() {
        DoctorVerification verification = DoctorVerification.builder()
                .user(testUser)
                .status(VerificationStatus.PENDING)
                .build();
        verification.setId(7L);
        when(doctorVerificationRepository.findPageByStatusOrderByCreatedAtAscIdAsc(
                eq(VerificationStatus.PENDING), any(PageRequest.class)))
                .thenReturn(new PageImpl<>(List.of(verification), PageRequest.of(0, 1), 4));

        var response = doctorVerificationService.getPendingRequestsPage(PageRequest.of(0, 1));

        assertEquals(1, response.getContent().size());
        assertEquals(4, response.getTotalElements());
        assertEquals(4, response.getTotalPages());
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
    void submitRequest_rejectsAdminEvenWhenCalledDirectly() {
        testUser.setRole(Role.ADMIN);
        when(familySecurityUtil.getCurrentUser()).thenReturn(testUser);

        assertThrows(BadRequestException.class, () -> doctorVerificationService.submitRequest(submitRequest));

        verifyNoInteractions(doctorVerificationRepository, mediaService);
    }

    @Test
    void submitRequest_shouldThrowBadRequest_whenRequestIsAlreadyPending() {
        when(familySecurityUtil.getCurrentUser()).thenReturn(testUser);
        DoctorVerification pending = DoctorVerification.builder()
                .user(testUser)
                .documentUrl("https://medicare.com/docs/already-pending.pdf")
                .status(VerificationStatus.PENDING)
                .build();
        pending.setId(10L);
        when(doctorVerificationRepository.findByUserId(1L)).thenReturn(Optional.of(pending));

        assertThrows(BadRequestException.class, () -> doctorVerificationService.submitRequest(submitRequest));
        verify(doctorVerificationRepository, never()).save(any());
        verifyNoInteractions(mediaService);
    }

    @Test
    void submitRequest_allowsReplacementWhenPendingLegacyEvidenceIsMissing() {
        when(familySecurityUtil.getCurrentUser()).thenReturn(testUser);
        DoctorVerification pendingWithoutEvidence = DoctorVerification.builder()
                .user(testUser)
                .status(VerificationStatus.PENDING)
                .build();
        pendingWithoutEvidence.setId(10L);
        when(doctorVerificationRepository.findByUserId(1L))
                .thenReturn(Optional.of(pendingWithoutEvidence));
        String canonicalUrl = "http://localhost:8080/media/files/doctor-verifications/1/2026/08/550e8400-e29b-41d4-a716-446655440000.png";
        when(mediaService.bindVerificationDocumentUrl(submitRequest.getDocumentUrl(), 1L, null))
                .thenReturn(canonicalUrl);
        when(doctorVerificationRepository.save(pendingWithoutEvidence)).thenReturn(pendingWithoutEvidence);

        DoctorVerificationResponse response = doctorVerificationService.submitRequest(submitRequest);

        assertEquals(VerificationStatus.PENDING, response.getStatus());
        assertEquals(canonicalUrl, response.getDocumentUrl());
        verify(mediaService).bindVerificationDocumentUrl(submitRequest.getDocumentUrl(), 1L, null);
        verify(doctorVerificationRepository).save(pendingWithoutEvidence);
    }

    @Test
    void submitRequest_shouldUpdateExistingRequest_whenStatusIsRejected() {
        String canonicalUrl = "http://localhost:8080/media/files/doctor-verifications/1/2026/08/550e8400-e29b-41d4-a716-446655440000.png";
        when(familySecurityUtil.getCurrentUser()).thenReturn(testUser);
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
        assertNull(response.getLatestAudit());

        verify(mediaService).bindVerificationDocumentUrl(submitRequest.getDocumentUrl(), 1L, "http://old.pdf");
        verify(doctorVerificationRepository).save(existingRejected);
        verify(doctorVerificationAuditRepository, never()).findLatestByDoctorVerificationIds(any());
    }

    @Test
    void submitRequest_blocksSelfResubmissionAfterDoctorRightsWereRevoked() {
        DoctorVerification revokedVerification = DoctorVerification.builder()
                .user(testUser)
                .certificationNumber("OLD-CERT")
                .specialty("General")
                .hospitalName("Old Hospital")
                .documentUrl("http://old.pdf")
                .status(VerificationStatus.REJECTED)
                .rejectionReason("Quyền bác sĩ đã bị thu hồi bởi Admin")
                .build();
        revokedVerification.setId(10L);

        when(familySecurityUtil.getCurrentUser()).thenReturn(testUser);
        when(doctorVerificationRepository.findByUserId(1L)).thenReturn(Optional.of(revokedVerification));
        when(doctorVerificationAuditRepository.existsByDoctorVerificationIdAndDecision(
                10L, DoctorVerificationDecision.REVOKED)).thenReturn(true);

        assertThrows(BadRequestException.class, () -> doctorVerificationService.submitRequest(submitRequest));

        verify(doctorVerificationAuditRepository).existsByDoctorVerificationIdAndDecision(
                10L, DoctorVerificationDecision.REVOKED);
        verify(doctorVerificationRepository, never()).save(any());
        verifyNoInteractions(mediaService);
    }

    @Test
    void submitRequest_usesCanonicalValidatedUrlBeforeMutation() {
        String inputUrl = "https://evil-host.com/media/files/doctor-verifications/1/2026/08/550e8400-e29b-41d4-a716-446655440000.png";
        String canonicalUrl = "http://localhost:8080/media/files/doctor-verifications/1/2026/08/550e8400-e29b-41d4-a716-446655440000.png";
        submitRequest.setDocumentUrl(inputUrl);

        when(familySecurityUtil.getCurrentUser()).thenReturn(testUser);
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
                .hospitalName("MediCare Children Hospital")
                .documentUrl("/media/files/doctor-verifications/1/2026/10/certificate.png")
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

        ApproveDoctorVerificationRequest approvalRequest = new ApproveDoctorVerificationRequest();
        approvalRequest.setVerifiedScope("Pediatrics at the submitted clinic");
        approvalRequest.setReviewNotes("Uploaded document reviewed by an administrator.");
        approvalRequest.setCredentialValidUntil(LocalDate.of(2030, 5, 31));
        DoctorVerificationResponse response = doctorVerificationService.approveRequest(10L, approvalRequest);

        InOrder lockOrder = inOrder(doctorVerificationRepository, userRepository);
        lockOrder.verify(doctorVerificationRepository).findById(10L);
        lockOrder.verify(userRepository).findAllByIdInOrderByIdAscForUpdate(List.of(1L));
        lockOrder.verify(doctorVerificationRepository).findByIdForUpdate(10L);

        assertNotNull(response);
        assertEquals(VerificationStatus.APPROVED, response.getStatus());
        assertEquals(Role.DOCTOR, testUser.getRole());

        org.mockito.ArgumentCaptor<DoctorVerificationAudit> auditCaptor =
                org.mockito.ArgumentCaptor.forClass(DoctorVerificationAudit.class);
        verify(doctorVerificationAuditRepository).save(auditCaptor.capture());
        DoctorVerificationAudit audit = auditCaptor.getValue();
        assertEquals(DoctorVerificationDecision.APPROVED, audit.getDecision());
        assertEquals(99L, audit.getReviewerUserId());
        assertNotNull(audit.getDecidedAt());
        assertEquals("UPLOADED_DOCUMENTS", audit.getReviewMethod());
        assertEquals(pendingVerification.getDocumentUrl(), audit.getEvidenceDocumentUrl());
        assertEquals("CERT-12345", audit.getEvidenceCertificationNumber());
        assertEquals("Nhi khoa", audit.getEvidenceSpecialty());
        assertEquals("MediCare Children Hospital", audit.getEvidenceHospitalName());
        assertEquals("Pediatrics at the submitted clinic", audit.getVerifiedScope());
        assertEquals("Uploaded document reviewed by an administrator.", audit.getReviewNotes());
        assertEquals(LocalDate.of(2030, 5, 31), audit.getCredentialValidUntil());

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
    void applicantRequestResponseDoesNotExposeAdminReviewRationaleOrAuditDetails() throws Exception {
        testUser.setRole(Role.USER);
        DoctorVerification verification = DoctorVerification.builder()
                .user(testUser)
                .certificationNumber("CERT-12345")
                .specialty("Pediatrics")
                .hospitalName("City Clinic")
                .documentUrl("/media/files/doctor-verifications/1/certificate.pdf")
                .status(VerificationStatus.PENDING)
                .credentialNoExpiryConfirmed(true)
                .credentialNoExpiryReason("Administrative internal review rationale")
                .build();
        verification.setId(10L);
        when(familySecurityUtil.getCurrentUser()).thenReturn(testUser);
        when(doctorVerificationRepository.findByUserId(1L)).thenReturn(Optional.of(verification));

        DoctorVerificationResponse response = doctorVerificationService.getMyRequest();
        String applicantJson = new ObjectMapper().writeValueAsString(response);
        String adminAuditJson = new ObjectMapper().writeValueAsString(
                DoctorVerificationReviewAuditResponse.builder()
                        .credentialNoExpiryReason("Administrative internal review rationale")
                        .reviewNotes("Reviewed uploaded evidence")
                        .reviewerUserId(99L)
                        .build());

        assertTrue(response.isCredentialNoExpiryConfirmed());
        assertNull(response.getLatestAudit());
        assertFalse(applicantJson.contains("credentialNoExpiryReason"));
        assertFalse(applicantJson.contains("reviewNotes"));
        assertFalse(applicantJson.contains("reviewerUserId"));
        assertTrue(adminAuditJson.contains("credentialNoExpiryReason"));
    }

    @Test
    void approveRequest_rejectsNonPendingRequestsWithoutAppendingAudit() {
        DoctorVerification rejectedVerification = DoctorVerification.builder()
                .user(testUser)
                .certificationNumber("CERT-12345")
                .specialty("Pediatrics")
                .hospitalName("City Clinic")
                .documentUrl("/media/files/doctor-verifications/1/2026/10/certificate.png")
                .status(VerificationStatus.REJECTED)
                .build();
        rejectedVerification.setId(10L);
        when(doctorVerificationRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(rejectedVerification));

        ApproveDoctorVerificationRequest request = new ApproveDoctorVerificationRequest();
        request.setVerifiedScope("Pediatrics");
        request.setReviewNotes("Reviewed uploaded document.");
        request.setCredentialValidUntil(java.time.LocalDate.now(DoctorCredentialPolicy.BUSINESS_ZONE).plusDays(30));
        when(doctorVerificationRepository.findById(10L)).thenReturn(Optional.of(rejectedVerification));
        when(doctorVerificationRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(rejectedVerification));
        when(userRepository.findAllByIdInOrderByIdAscForUpdate(List.of(testUser.getId())))
                .thenReturn(List.of(testUser));

        assertThrows(BadRequestException.class, () -> doctorVerificationService.approveRequest(10L, request));

        verifyNoInteractions(doctorVerificationAuditRepository, chatGroupRepository, notificationService);
    }

    @Test
    void approveRequestRequiresExplicitCurrentValidityAndRejectsConflictingOrPastDates() {
        ApproveDoctorVerificationRequest pastDate = approvalRequest();
        pastDate.setCredentialValidUntil(LocalDate.now(
                com.medicare.backend.features.doctorverification.service.DoctorCredentialPolicy.BUSINESS_ZONE)
                .minusDays(1));

        ApproveDoctorVerificationRequest missingValidityDecision = approvalRequest();

        ApproveDoctorVerificationRequest conflictingDecision = approvalRequest();
        conflictingDecision.setCredentialValidUntil(LocalDate.now(
                com.medicare.backend.features.doctorverification.service.DoctorCredentialPolicy.BUSINESS_ZONE));
        conflictingDecision.setCredentialNoExpiryConfirmed(true);
        conflictingDecision.setCredentialNoExpiryReason("No printed expiry");

        assertThrows(BadRequestException.class,
                () -> doctorVerificationService.approveRequest(10L, pastDate));
        assertThrows(BadRequestException.class,
                () -> doctorVerificationService.approveRequest(10L, missingValidityDecision));
        assertThrows(BadRequestException.class,
                () -> doctorVerificationService.approveRequest(10L, conflictingDecision));

        verifyNoInteractions(doctorVerificationRepository, doctorVerificationAuditRepository,
                userRepository, chatGroupRepository, notificationService);
    }

    private ApproveDoctorVerificationRequest approvalRequest() {
        ApproveDoctorVerificationRequest request = new ApproveDoctorVerificationRequest();
        request.setVerifiedScope("Pediatrics");
        request.setReviewNotes("Uploaded document reviewed by an administrator.");
        return request;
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
                .certificationNumber("CERT-12345")
                .specialty("Pediatrics")
                .hospitalName("City Clinic")
                .documentUrl("/media/files/doctor-verifications/1/2026/10/certificate.png")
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

        org.mockito.ArgumentCaptor<DoctorVerificationAudit> auditCaptor =
                org.mockito.ArgumentCaptor.forClass(DoctorVerificationAudit.class);
        verify(doctorVerificationAuditRepository).save(auditCaptor.capture());
        DoctorVerificationAudit audit = auditCaptor.getValue();
        assertEquals(DoctorVerificationDecision.REVOKED, audit.getDecision());
        assertEquals(99L, audit.getReviewerUserId());
        assertNotNull(audit.getDecidedAt());
        assertEquals("ADMIN_ACTION", audit.getReviewMethod());
        assertEquals(approvedVerification.getDocumentUrl(), audit.getEvidenceDocumentUrl());
        assertEquals("Quyền bác sĩ đã bị thu hồi bởi Admin", audit.getReviewNotes());

        when(familySecurityUtil.getCurrentUser()).thenReturn(testUser);
        DoctorVerificationResponse response = doctorVerificationService.getMyRequest();
        assertEquals(VerificationStatus.REJECTED, response.getStatus());
        assertNull(response.getLatestAudit());
        verify(doctorVerificationAuditRepository, never()).findLatestByDoctorVerificationIds(any());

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
    void submitRequest_rejectsNullPayloadBeforeAuthenticationOrPersistence() {
        assertThrows(BadRequestException.class,
                () -> doctorVerificationService.submitRequest(null));

        verifyNoInteractions(familySecurityUtil, userRepository, doctorVerificationRepository,
                mediaService);
    }

    @Test
    void submitRequest_rejectsOversizedFieldsBeforeAuthenticationOrPersistence() {
        SubmitDoctorVerificationRequest oversizedCertification = new SubmitDoctorVerificationRequest();
        oversizedCertification.setCertificationNumber("c".repeat(101));
        oversizedCertification.setSpecialty("Pediatrics");
        oversizedCertification.setHospitalName("Clinic");
        oversizedCertification.setDocumentUrl("https://medicare.com/docs/cert.pdf");

        assertThrows(BadRequestException.class, () -> doctorVerificationService.submitRequest(oversizedCertification));

        SubmitDoctorVerificationRequest oversizedDocumentUrl = new SubmitDoctorVerificationRequest();
        oversizedDocumentUrl.setCertificationNumber("CERT-12345");
        oversizedDocumentUrl.setSpecialty("Pediatrics");
        oversizedDocumentUrl.setHospitalName("Clinic");
        oversizedDocumentUrl.setDocumentUrl("x".repeat(1001));
        assertThrows(BadRequestException.class, () -> doctorVerificationService.submitRequest(oversizedDocumentUrl));

        verifyNoInteractions(familySecurityUtil, userRepository, doctorVerificationRepository, mediaService);
    }

    @Test
    void rejectRequest_rejectsOversizedReasonBeforeLookupOrMutation() {
        RejectDoctorVerificationRequest request = new RejectDoctorVerificationRequest();
        request.setRejectionReason("r".repeat(1001));

        assertThrows(BadRequestException.class, () -> doctorVerificationService.rejectRequest(10L, request));

        verifyNoInteractions(doctorVerificationRepository, userRepository, notificationService);
    }

    @Test
    void rejectRequest_rejectsNullPayloadBeforeLookupOrMutation() {
        assertThrows(BadRequestException.class,
                () -> doctorVerificationService.rejectRequest(10L, null));

        verifyNoInteractions(doctorVerificationRepository, userRepository, notificationService);
    }

    @Test
    void rejectRequest_shouldSaveRejectionReason_whenPending() {
        DoctorVerification pendingVerification = DoctorVerification.builder()
                .user(testUser)
                .certificationNumber("CERT-12345")
                .specialty("Pediatrics")
                .hospitalName("City Clinic")
                .documentUrl("/media/files/doctor-verifications/1/2026/10/certificate.png")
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

        org.mockito.ArgumentCaptor<DoctorVerificationAudit> auditCaptor =
                org.mockito.ArgumentCaptor.forClass(DoctorVerificationAudit.class);
        verify(doctorVerificationAuditRepository).save(auditCaptor.capture());
        DoctorVerificationAudit audit = auditCaptor.getValue();
        assertEquals(DoctorVerificationDecision.REJECTED, audit.getDecision());
        assertEquals(99L, audit.getReviewerUserId());
        assertNotNull(audit.getDecidedAt());
        assertEquals("UPLOADED_DOCUMENTS", audit.getReviewMethod());
        assertEquals(pendingVerification.getDocumentUrl(), audit.getEvidenceDocumentUrl());
        assertEquals("CERT-12345", audit.getEvidenceCertificationNumber());
        assertEquals("Pediatrics", audit.getEvidenceSpecialty());
        assertEquals("City Clinic", audit.getEvidenceHospitalName());
        assertNull(audit.getVerifiedScope());
        assertEquals("Document is unreadable.", audit.getReviewNotes());
        assertNull(audit.getCredentialValidUntil());
    }

    @Test
    void getMyRequest_doesNotExposeAdminAuditMetadataToApplicant() {
        DoctorVerification verification = DoctorVerification.builder()
                .user(testUser)
                .certificationNumber("CERT-12345")
                .specialty("Pediatrics")
                .hospitalName("City Clinic")
                .documentUrl("/media/files/doctor-verifications/1/2026/10/certificate.png")
                .status(VerificationStatus.APPROVED)
                .build();
        verification.setId(10L);
        when(familySecurityUtil.getCurrentUser()).thenReturn(testUser);
        when(doctorVerificationRepository.findByUserId(1L)).thenReturn(Optional.of(verification));
        DoctorVerificationResponse response = doctorVerificationService.getMyRequest();

        assertNull(response.getLatestAudit());
        verifyNoInteractions(doctorVerificationAuditRepository);
    }
}
