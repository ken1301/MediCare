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
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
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

    @InjectMocks
    private ConsultationMessageServiceImpl consultationMessageService;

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
    void getMessagesPage_preservesThreadAuthorizationAndCount() {
        User patient = user(1L, "patient@example.com", "Patient", Role.USER);
        User doctor = user(2L, "doctor@example.com", "Doctor", Role.DOCTOR);
        ConsultationThread thread = ConsultationThread.builder()
                .patient(patient)
                .doctor(doctor)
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
        when(consultationMessageRepository.findPageByThreadIdOrderByCreatedAtAscIdAsc(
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
    void sendMessage_notifiesOtherThreadParticipant() {
        User patient = user(1L, "patient@example.com", "Patient", Role.USER);
        User doctor = user(2L, "doctor@example.com", "Doctor", Role.DOCTOR);
        ConsultationThread thread = ConsultationThread.builder()
                .patient(patient)
                .doctor(doctor)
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
        when(bookingRequestRepository.findLatestThreadBookingForMessageGate(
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
        verify(bookingRequestRepository).findLatestThreadBookingForMessageGate(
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
                contains("Patient: Xin chào bác sĩ"),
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
                .build();
        thread.setId(99L);

        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(doctor.getEmail(), null, List.of()));
        when(userRepository.findByEmail(doctor.getEmail())).thenReturn(Optional.of(doctor));
        when(consultationThreadRepository.findById(99L)).thenReturn(Optional.of(thread));
        when(doctorVerificationRepository.existsByUserIdAndStatus(doctor.getId(), VerificationStatus.APPROVED))
                .thenReturn(false);

        AccessDeniedException exception = assertThrows(AccessDeniedException.class,
                () -> consultationMessageService.sendMessage(99L, new SendConsultationMessageRequest()));
        assertEquals("Hồ sơ bác sĩ chưa được phê duyệt hoặc đã bị thu hồi", exception.getMessage());

        verifyNoInteractions(bookingRequestRepository, consultationMessageRepository, notificationService);
    }

    @Test
    void sendMessage_rejectsOversizedContentAtServiceBoundary() {
        User patient = user(1L, "patient@example.com", "Patient", Role.USER);
        User doctor = user(2L, "doctor@example.com", "Doctor", Role.DOCTOR);
        ConsultationThread thread = ConsultationThread.builder()
                .patient(patient)
                .doctor(doctor)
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
        when(bookingRequestRepository.findLatestThreadBookingForMessageGate(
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
}
