package com.medicare.backend.features.booking.service.impl;

import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.auth.repository.UserRepository;
import com.medicare.backend.features.booking.dto.request.SendConsultationMessageRequest;
import com.medicare.backend.features.booking.entity.BookingRequest;
import com.medicare.backend.features.booking.entity.ConsultationMessage;
import com.medicare.backend.features.booking.entity.ConsultationThread;
import com.medicare.backend.features.booking.enums.BookingRequestType;
import com.medicare.backend.features.booking.enums.BookingStatus;
import com.medicare.backend.features.booking.repository.BookingRequestRepository;
import com.medicare.backend.features.booking.repository.ConsultationMessageRepository;
import com.medicare.backend.features.booking.repository.ConsultationThreadRepository;
import com.medicare.backend.features.notification.enums.NotificationType;
import com.medicare.backend.features.notification.service.NotificationService;
import com.medicare.backend.features.doctorverification.enums.VerificationStatus;
import com.medicare.backend.features.doctorverification.repository.DoctorVerificationRepository;
import com.medicare.backend.features.doctorverification.service.DoctorCredentialPolicy;
import com.medicare.backend.features.family.util.FamilySecurityUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import com.medicare.backend.core.api.PageResponse;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;
import com.medicare.backend.core.exception.BadRequestException;

@ExtendWith(MockitoExtension.class)
class ConsultationMessageServiceImplTest {

    @Mock
    private ConsultationMessageRepository consultationMessageRepository;
    @Mock
    private ConsultationThreadRepository consultationThreadRepository;
    @Mock
    private BookingRequestRepository bookingRequestRepository;
    @Mock
    private DoctorVerificationRepository doctorVerificationRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private NotificationService notificationService;
    @Mock
    private DoctorCredentialPolicy doctorCredentialPolicy;
    @Mock
    private FamilySecurityUtil familySecurityUtil;

    @InjectMocks
    private ConsultationMessageServiceImpl consultationMessageService;

    @BeforeEach
    void configureCredentialPolicy() {
        lenient().when(doctorCredentialPolicy.isEligibleDoctor(any(User.class))).thenReturn(true);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void invalidThreadIds_failClosedBeforeAuthenticationOrRepositoryAccess() {
        assertThrows(BadRequestException.class, () -> consultationMessageService.getMessages(0L));
        assertThrows(BadRequestException.class,
                () -> consultationMessageService.sendMessage(null, new SendConsultationMessageRequest()));

        verifyNoInteractions(
                consultationMessageRepository,
                consultationThreadRepository,
                bookingRequestRepository,
                doctorVerificationRepository,
                userRepository,
                notificationService
        );
    }

    @Test
    void nullMessagePayload_failsClosedBeforeAuthenticationOrRepositoryAccess() {
        assertThrows(BadRequestException.class, () -> consultationMessageService.sendMessage(99L, null));

        verifyNoInteractions(
                consultationMessageRepository,
                consultationThreadRepository,
                bookingRequestRepository,
                doctorVerificationRepository,
                userRepository,
                notificationService
        );
    }

    @Test
    void patientCannotReadOrSendWhenConsultationThreadHasNoHealthProfile() {
        User patient = user(1L, "patient@example.com", "Patient", Role.USER);
        User doctor = user(2L, "doctor@example.com", "Doctor", Role.DOCTOR);
        ConsultationThread thread = ConsultationThread.builder()
                .patient(patient)
                .doctor(doctor)
                .build();
        thread.setId(99L);
        SendConsultationMessageRequest request = new SendConsultationMessageRequest();
        request.setContent("Follow-up question");

        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(patient.getEmail(), null, List.of()));
        when(userRepository.findByEmail(patient.getEmail())).thenReturn(Optional.of(patient));
        when(consultationThreadRepository.findById(99L)).thenReturn(Optional.of(thread));

        assertThrows(AccessDeniedException.class, () -> consultationMessageService.getMessages(99L));
        assertThrows(AccessDeniedException.class,
                () -> consultationMessageService.sendMessage(99L, request));

        verifyNoInteractions(consultationMessageRepository, bookingRequestRepository, notificationService);
    }

    @Test
    void getMessagesPage_preservesThreadAuthorizationAndCount() {
        User patient = user(1L, "patient@example.com", "Patient", Role.USER);
        User doctor = user(2L, "doctor@example.com", "Doctor", Role.DOCTOR);
        ConsultationThread thread = ConsultationThread.builder()
                .patient(patient)
                .doctor(doctor)
                .healthProfile(personalProfile(patient))
                .build();
        thread.setId(99L);
        ConsultationMessage message = ConsultationMessage.builder()
                .thread(thread)
                .sender(doctor)
                .content("Hello")
                .build();
        message.setId(700L);

        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(patient.getEmail(), null, List.of()));
        when(userRepository.findByEmail(patient.getEmail())).thenReturn(Optional.of(patient));
        when(consultationThreadRepository.findById(99L)).thenReturn(Optional.of(thread));
        when(consultationMessageRepository.findLatestPageByThreadId(
                eq(99L), any(PageRequest.class)))
                .thenReturn(new PageImpl<>(List.of(message), PageRequest.of(0, 1), 4));

        PageResponse<com.medicare.backend.features.booking.dto.response.ConsultationMessageResponse> response =
                consultationMessageService.getMessagesPage(99L, PageRequest.of(0, 1));

        assertEquals(1, response.getContent().size());
        assertEquals(4, response.getTotalElements());
        assertEquals(4, response.getTotalPages());
        assertEquals(700L, response.getContent().get(0).getId());
        assertEquals(2L, response.getContent().get(0).getSenderId());
    }

    @Test
    void getMessages_keepsPatientReadOnlyAccessToHistoryAfterDoctorExpires() {
        User patient = user(1L, "patient@example.com", "Patient", Role.USER);
        User doctor = user(2L, "doctor@example.com", "Doctor", Role.USER);
        ConsultationThread thread = ConsultationThread.builder()
                .patient(patient)
                .doctor(doctor)
                .healthProfile(personalProfile(patient))
                .build();
        thread.setId(99L);
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(patient.getEmail(), null, List.of()));
        when(userRepository.findByEmail(patient.getEmail())).thenReturn(Optional.of(patient));
        when(consultationThreadRepository.findById(99L)).thenReturn(Optional.of(thread));
        when(consultationMessageRepository.findAllByThreadIdOrderByCreatedAtAscIdAsc(99L)).thenReturn(List.of());

        assertTrue(consultationMessageService.getMessages(99L).isEmpty());
        verify(consultationMessageRepository).findAllByThreadIdOrderByCreatedAtAscIdAsc(99L);
    }

    @Test
    void patientLosesConsultationReadAndSendAccessAfterFamilyProfileAccessIsRevoked() {
        User patient = user(1L, "patient@example.com", "Patient", Role.USER);
        User doctor = user(2L, "doctor@example.com", "Doctor", Role.DOCTOR);
        var family = com.medicare.backend.features.family.entity.Family.builder().build();
        family.setId(55L);
        var profile = com.medicare.backend.features.healthprofile.entity.HealthProfile.builder()
                .family(family)
                .fullName("Dependent")
                .build();
        ConsultationThread thread = ConsultationThread.builder()
                .patient(patient)
                .doctor(doctor)
                .healthProfile(profile)
                .build();
        thread.setId(99L);
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(patient.getEmail(), null, List.of()));
        when(userRepository.findByEmail(patient.getEmail())).thenReturn(Optional.of(patient));
        when(consultationThreadRepository.findById(99L)).thenReturn(Optional.of(thread));
        org.mockito.Mockito.doThrow(new AccessDeniedException("family membership revoked"))
                .when(familySecurityUtil).checkCanReadHealthProfile(profile, patient);

        assertThrows(AccessDeniedException.class, () -> consultationMessageService.getMessages(99L));
        assertThrows(AccessDeniedException.class,
                () -> consultationMessageService.getMessagesPage(99L, PageRequest.of(0, 50)));
        assertThrows(AccessDeniedException.class,
                () -> consultationMessageService.sendMessage(99L, new SendConsultationMessageRequest()));

        verifyNoInteractions(consultationMessageRepository, bookingRequestRepository, notificationService);
    }

    @Test
    void sendMessage_rejectsPatientActionAfterDoctorExpires() {
        User patient = user(1L, "patient@example.com", "Patient", Role.USER);
        User doctor = user(2L, "doctor@example.com", "Doctor", Role.USER);
        ConsultationThread thread = ConsultationThread.builder()
                .patient(patient)
                .doctor(doctor)
                .healthProfile(personalProfile(patient))
                .build();
        thread.setId(99L);
        SendConsultationMessageRequest request = new SendConsultationMessageRequest();
        request.setContent("Follow-up question");
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(patient.getEmail(), null, List.of()));
        when(userRepository.findByEmail(patient.getEmail())).thenReturn(Optional.of(patient));
        when(consultationThreadRepository.findById(99L)).thenReturn(Optional.of(thread));
        when(doctorCredentialPolicy.isEligibleDoctor(doctor)).thenReturn(false);

        assertThrows(AccessDeniedException.class,
                () -> consultationMessageService.sendMessage(99L, request));
        verifyNoInteractions(bookingRequestRepository, consultationMessageRepository, notificationService);
    }

    @Test
    void sendMessage_notifiesOtherThreadParticipant() {
        User patient = user(1L, "patient@example.com", "Patient", Role.USER);
        User doctor = user(2L, "doctor@example.com", "Doctor", Role.DOCTOR);
        ConsultationThread thread = ConsultationThread.builder()
                .patient(patient)
                .doctor(doctor)
                .healthProfile(personalProfile(patient))
                .build();
        thread.setId(99L);
        BookingRequest booking = BookingRequest.builder()
                .patient(patient)
                .doctor(doctor)
                .thread(thread)
                .requestType(BookingRequestType.ONLINE_CHAT)
                .status(BookingStatus.APPROVED)
                .note("Need help")
                .build();
        booking.setId(501L);
        SendConsultationMessageRequest request = new SendConsultationMessageRequest();
        request.setContent("Xin chào bác sĩ");

        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(patient.getEmail(), null, List.of())
        );
        when(userRepository.findByEmail(patient.getEmail())).thenReturn(Optional.of(patient));
        when(consultationThreadRepository.findById(99L)).thenReturn(Optional.of(thread));
        when(bookingRequestRepository.findFirstByThreadIdAndRequestTypeAndStatusInOrderByCreatedAtDescIdDesc(
                eq(99L),
                eq(BookingRequestType.ONLINE_CHAT),
                any()
        )).thenReturn(Optional.of(booking));
        when(consultationMessageRepository.save(any(ConsultationMessage.class))).thenAnswer(invocation -> {
            ConsultationMessage message = invocation.getArgument(0);
            message.setId(700L);
            return message;
        });

        consultationMessageService.sendMessage(99L, request);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<BookingStatus>> statusCaptor = ArgumentCaptor.forClass((Class<List<BookingStatus>>) (Class<?>) List.class);
        verify(bookingRequestRepository).findFirstByThreadIdAndRequestTypeAndStatusInOrderByCreatedAtDescIdDesc(
                eq(99L),
                eq(BookingRequestType.ONLINE_CHAT),
                statusCaptor.capture()
        );
        List<BookingStatus> gateStatuses = statusCaptor.getValue();
        assertTrue(gateStatuses.containsAll(List.of(
                BookingStatus.APPROVED,
                BookingStatus.ACTIVE,
                BookingStatus.RESTRICTED,
                BookingStatus.COMPLETED
        )));
        assertFalse(gateStatuses.contains(BookingStatus.PENDING));
        assertFalse(gateStatuses.contains(BookingStatus.REJECTED));

        verify(notificationService).createNotificationForUser(
                eq(doctor),
                eq("Tin nhắn tư vấn mới"),
                eq("Bạn có tin nhắn tư vấn mới."),
                eq(NotificationType.CHAT),
                eq("BOOKING_REQUEST"),
                eq(501L)
        );
    }

    @Test
    void sendMessage_rejectsNonParticipantBeforeBookingLookup() {
        User patient = user(1L, "patient@example.com", "Patient", Role.USER);
        User doctor = user(2L, "doctor@example.com", "Doctor", Role.DOCTOR);
        User outsider = user(3L, "outsider@example.com", "Outsider", Role.USER);
        ConsultationThread thread = ConsultationThread.builder()
                .patient(patient)
                .doctor(doctor)
                .healthProfile(personalProfile(patient))
                .build();
        thread.setId(99L);

        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(outsider.getEmail(), null, List.of()));
        when(userRepository.findByEmail(outsider.getEmail())).thenReturn(Optional.of(outsider));
        when(consultationThreadRepository.findById(99L)).thenReturn(Optional.of(thread));

        assertThrows(BadRequestException.class,
                () -> consultationMessageService.sendMessage(99L, new SendConsultationMessageRequest()));

        verifyNoInteractions(bookingRequestRepository, consultationMessageRepository, notificationService);
    }

    @Test
    void sendMessage_rejectsRevokedDoctorBeforeBookingLookup() {
        User patient = user(1L, "patient@example.com", "Patient", Role.USER);
        User doctor = user(2L, "doctor@example.com", "Doctor", Role.DOCTOR);
        doctor.setIsActive(true);
        ConsultationThread thread = ConsultationThread.builder()
                .patient(patient)
                .doctor(doctor)
                .healthProfile(personalProfile(patient))
                .build();
        thread.setId(99L);

        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(doctor.getEmail(), null, List.of()));
        when(userRepository.findByEmail(doctor.getEmail())).thenReturn(Optional.of(doctor));
        when(consultationThreadRepository.findById(99L)).thenReturn(Optional.of(thread));
        when(doctorCredentialPolicy.isEligibleDoctor(doctor)).thenReturn(false);

        AccessDeniedException exception = assertThrows(AccessDeniedException.class,
                () -> consultationMessageService.sendMessage(99L, new SendConsultationMessageRequest()));
        assertEquals("Phiên tư vấn không còn được phép do hồ sơ bác sĩ hết hạn hoặc chưa đủ điều kiện",
                exception.getMessage());

        verifyNoInteractions(bookingRequestRepository, consultationMessageRepository, notificationService);
    }

    @Test
    void sendMessage_rejectsOversizedContentAtServiceBoundary() {
        User patient = user(1L, "patient@example.com", "Patient", Role.USER);
        User doctor = user(2L, "doctor@example.com", "Doctor", Role.DOCTOR);
        ConsultationThread thread = ConsultationThread.builder()
                .patient(patient)
                .doctor(doctor)
                .healthProfile(personalProfile(patient))
                .build();
        thread.setId(99L);
        BookingRequest booking = BookingRequest.builder()
                .patient(patient)
                .doctor(doctor)
                .thread(thread)
                .requestType(BookingRequestType.ONLINE_CHAT)
                .status(BookingStatus.APPROVED)
                .build();

        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(patient.getEmail(), null, List.of()));
        when(userRepository.findByEmail(patient.getEmail())).thenReturn(Optional.of(patient));
        when(consultationThreadRepository.findById(99L)).thenReturn(Optional.of(thread));
        when(bookingRequestRepository.findFirstByThreadIdAndRequestTypeAndStatusInOrderByCreatedAtDescIdDesc(
                eq(99L), eq(BookingRequestType.ONLINE_CHAT), any()))
                .thenReturn(Optional.of(booking));

        SendConsultationMessageRequest request = new SendConsultationMessageRequest();
        request.setContent("m".repeat(4001));

        assertThrows(BadRequestException.class, () -> consultationMessageService.sendMessage(99L, request));
        verifyNoInteractions(consultationMessageRepository, notificationService);
    }

    private static User user(Long id, String email, String fullName, Role role) {
        User user = User.builder()
                .email(email)
                .fullName(fullName)
                .role(role)
                .build();
        user.setId(id);
        return user;
    }

    private static com.medicare.backend.features.healthprofile.entity.HealthProfile personalProfile(User patient) {
        return com.medicare.backend.features.healthprofile.entity.HealthProfile.builder()
                .user(patient)
                .fullName(patient.getFullName())
                .build();
    }
}
