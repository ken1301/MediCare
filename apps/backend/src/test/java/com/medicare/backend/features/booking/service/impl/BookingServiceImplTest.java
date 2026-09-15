package com.medicare.backend.features.booking.service.impl;

import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.core.api.PageResponse;
import com.medicare.backend.core.exception.DuplicateActiveConsultationException;
import com.medicare.backend.features.appointment.repository.AppointmentRepository;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.auth.repository.UserRepository;
import com.medicare.backend.features.booking.dto.request.CancelBookingRequest;
import com.medicare.backend.features.booking.dto.request.ConfirmBookingScheduleRequest;
import com.medicare.backend.features.booking.dto.request.RejectBookingRequest;
import com.medicare.backend.features.booking.dto.request.CreateBookingRequest;
import com.medicare.backend.features.booking.dto.response.BookingResponse;
import com.medicare.backend.features.booking.dto.response.ConsultationThreadInboxResponse;
import com.medicare.backend.features.booking.entity.BookingRequest;
import com.medicare.backend.features.booking.entity.ConsultationThread;
import com.medicare.backend.features.booking.enums.BookingRequestType;
import com.medicare.backend.features.booking.enums.BookingStatus;
import com.medicare.backend.features.booking.repository.BookingRequestRepository;
import com.medicare.backend.features.booking.repository.ConsultationThreadRepository;
import com.medicare.backend.features.doctorverification.dto.response.DoctorSummaryResponse;
import com.medicare.backend.features.doctorverification.entity.DoctorVerification;
import com.medicare.backend.features.doctorverification.enums.VerificationStatus;
import com.medicare.backend.features.doctorverification.repository.DoctorVerificationRepository;
import com.medicare.backend.features.family.util.FamilySecurityUtil;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import com.medicare.backend.features.healthprofile.repository.HealthProfileRepository;
import com.medicare.backend.features.notification.enums.NotificationType;
import com.medicare.backend.features.notification.service.NotificationService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BookingServiceImplTest {

    @Mock
    private BookingRequestRepository bookingRequestRepository;
    @Mock
    private ConsultationThreadRepository consultationThreadRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private DoctorVerificationRepository doctorVerificationRepository;
    @Mock
    private HealthProfileRepository healthProfileRepository;
    @Mock
    private AppointmentRepository appointmentRepository;
    @Mock
    private FamilySecurityUtil familySecurityUtil;
    @Mock
    private NotificationService notificationService;

    @InjectMocks
    private BookingServiceImpl bookingService;

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void invalidBookingIds_failClosedBeforeAuthenticationOrRepositoryAccess() {
        assertAll(
                () -> assertThrows(BadRequestException.class, () -> bookingService.approveBooking(0L)),
                () -> assertThrows(BadRequestException.class, () -> bookingService.confirmSchedule(0L, new ConfirmBookingScheduleRequest())),
                () -> assertThrows(BadRequestException.class, () -> bookingService.rejectBooking(0L, new RejectBookingRequest())),
                () -> assertThrows(BadRequestException.class, () -> bookingService.cancelBooking(0L, new CancelBookingRequest())),
                () -> assertThrows(BadRequestException.class, () -> bookingService.completeConsultation(0L)),
                () -> assertThrows(BadRequestException.class, () -> bookingService.restrictMessaging(0L)),
                () -> assertThrows(BadRequestException.class, () -> bookingService.unrestrictMessaging(0L)),
                () -> assertThrows(BadRequestException.class, () -> bookingService.provisionConsultationThread(0L))
        );

        verifyNoInteractions(
                bookingRequestRepository,
                consultationThreadRepository,
                userRepository,
                doctorVerificationRepository,
                healthProfileRepository,
                appointmentRepository,
                familySecurityUtil,
                notificationService
        );
    }

    @Test
    void nullCreatePayload_failsClosedBeforeAuthenticationOrRepositoryAccess() {
        assertThrows(BadRequestException.class, () -> bookingService.createBookingRequest(null));

        verifyNoInteractions(
                bookingRequestRepository,
                consultationThreadRepository,
                userRepository,
                doctorVerificationRepository,
                healthProfileRepository,
                appointmentRepository,
                familySecurityUtil,
                notificationService
        );
    }

    @Test
    void createBookingRequest_rejectsMissingDoctorIdBeforeAuthenticationOrLocks() {
        CreateBookingRequest request = new CreateBookingRequest();
        request.setHealthProfileId(50L);
        request.setRequestType(com.medicare.backend.features.booking.enums.BookingRequestType.ONLINE_CHAT);
        request.setNote("Need online consultation");

        assertThrows(BadRequestException.class, () -> bookingService.createBookingRequest(request));

        verifyNoInteractions(bookingRequestRepository, consultationThreadRepository, userRepository,
                doctorVerificationRepository, healthProfileRepository, appointmentRepository,
                familySecurityUtil, notificationService);
    }

    @Test
    void nullCancelPayload_failsClosedBeforeAuthenticationOrRepositoryAccess() {
        assertThrows(BadRequestException.class, () -> bookingService.cancelBooking(1L, null));

        verifyNoInteractions(
                bookingRequestRepository,
                consultationThreadRepository,
                userRepository,
                doctorVerificationRepository,
                healthProfileRepository,
                appointmentRepository,
                familySecurityUtil,
                notificationService
        );
    }

    @Test
    void nullScheduleAndRejectionPayloads_failClosedBeforeRepositoryAccess() {
        assertAll(
                () -> assertThrows(BadRequestException.class,
                        () -> bookingService.confirmSchedule(1L, null)),
                () -> assertThrows(BadRequestException.class,
                        () -> bookingService.rejectBooking(1L, null))
        );

        verifyNoInteractions(
                bookingRequestRepository,
                consultationThreadRepository,
                userRepository,
                doctorVerificationRepository,
                healthProfileRepository,
                appointmentRepository,
                familySecurityUtil,
                notificationService
        );
    }

    @Test
    void rejectBooking_rejectsBlankOrOversizedReasonBeforeRepositoryAccess() {
        RejectBookingRequest blank = new RejectBookingRequest();
        blank.setRejectionReason("  \n\t");
        RejectBookingRequest oversized = new RejectBookingRequest();
        oversized.setRejectionReason("x".repeat(2001));

        assertAll(
                () -> assertThrows(BadRequestException.class, () -> bookingService.rejectBooking(1L, blank)),
                () -> assertThrows(BadRequestException.class, () -> bookingService.rejectBooking(1L, oversized))
        );

        verifyNoInteractions(
                bookingRequestRepository,
                consultationThreadRepository,
                userRepository,
                doctorVerificationRepository,
                healthProfileRepository,
                appointmentRepository,
                familySecurityUtil,
                notificationService
        );
    }

    @Test
    void confirmSchedule_rejectsPastScheduledAtBeforeAppointmentMutation() {
        User doctor = doctor();
        BookingRequest booking = pendingBooking(doctor, BookingRequestType.OFFLINE_CLINIC);
        ConfirmBookingScheduleRequest request = new ConfirmBookingScheduleRequest();
        request.setScheduledAt(Instant.now().minusSeconds(60));
        request.setConfirmedLocation("Clinic A");

        when(familySecurityUtil.getCurrentUser()).thenReturn(doctor);
        when(doctorVerificationRepository.existsByUserIdAndStatus(10L, VerificationStatus.APPROVED)).thenReturn(true);
        when(bookingRequestRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(booking));

        assertThrows(BadRequestException.class, () -> bookingService.confirmSchedule(1L, request));

        verifyNoInteractions(appointmentRepository);
        verify(bookingRequestRepository, never()).save(any());
    }

    @Test
    void confirmSchedule_requiresLocationForOfflineClinicBeforeAppointmentMutation() {
        User doctor = doctor();
        BookingRequest booking = pendingBooking(doctor, BookingRequestType.OFFLINE_CLINIC);
        ConfirmBookingScheduleRequest request = new ConfirmBookingScheduleRequest();
        request.setScheduledAt(Instant.now().plusSeconds(3600));
        request.setConfirmedLocation("   ");

        when(familySecurityUtil.getCurrentUser()).thenReturn(doctor);
        when(doctorVerificationRepository.existsByUserIdAndStatus(10L, VerificationStatus.APPROVED)).thenReturn(true);
        when(bookingRequestRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(booking));

        assertThrows(BadRequestException.class, () -> bookingService.confirmSchedule(1L, request));

        verifyNoInteractions(appointmentRepository);
        verify(bookingRequestRepository, never()).save(any());
    }

    @Test
    void confirmSchedule_rejectsActiveBookingWithoutStatusMutation() {
        User doctor = doctor();
        BookingRequest booking = pendingBooking(doctor, BookingRequestType.ONLINE_CHAT);
        booking.setStatus(BookingStatus.ACTIVE);
        ConfirmBookingScheduleRequest request = new ConfirmBookingScheduleRequest();
        request.setScheduledAt(Instant.now().plusSeconds(3600));

        when(familySecurityUtil.getCurrentUser()).thenReturn(doctor);
        when(doctorVerificationRepository.existsByUserIdAndStatus(10L, VerificationStatus.APPROVED)).thenReturn(true);
        when(bookingRequestRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(booking));

        BadRequestException ex = assertThrows(BadRequestException.class, () -> bookingService.confirmSchedule(1L, request));
        assertEquals("Không thể xác nhận lịch cho yêu cầu hiện tại", ex.getMessage());

        assertEquals(BookingStatus.ACTIVE, booking.getStatus());
        verifyNoInteractions(appointmentRepository);
        verify(bookingRequestRepository, never()).save(any());
    }

    @Test
    void confirmSchedule_rejectsRestrictedBookingWithoutStatusMutation() {
        User doctor = doctor();
        BookingRequest booking = pendingBooking(doctor, BookingRequestType.ONLINE_CHAT);
        booking.setStatus(BookingStatus.RESTRICTED);
        ConfirmBookingScheduleRequest request = new ConfirmBookingScheduleRequest();
        request.setScheduledAt(Instant.now().plusSeconds(3600));

        when(familySecurityUtil.getCurrentUser()).thenReturn(doctor);
        when(doctorVerificationRepository.existsByUserIdAndStatus(10L, VerificationStatus.APPROVED)).thenReturn(true);
        when(bookingRequestRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(booking));

        BadRequestException ex = assertThrows(BadRequestException.class, () -> bookingService.confirmSchedule(1L, request));
        assertEquals("Không thể xác nhận lịch cho yêu cầu hiện tại", ex.getMessage());

        assertEquals(BookingStatus.RESTRICTED, booking.getStatus());
        verifyNoInteractions(appointmentRepository);
        verify(bookingRequestRepository, never()).save(any());
    }

    @Test
    void confirmSchedule_acquiresLocksInAscendingOrderAndRejectsConflictForLiveBooking() {
        User doctor = doctor();
        BookingRequest booking = pendingBooking(doctor, BookingRequestType.OFFLINE_CLINIC);
        Instant scheduledAt = Instant.now().plusSeconds(3600);

        ConfirmBookingScheduleRequest request = new ConfirmBookingScheduleRequest();
        request.setScheduledAt(scheduledAt);
        request.setConfirmedLocation("Room 101");

        when(familySecurityUtil.getCurrentUser()).thenReturn(doctor);
        when(doctorVerificationRepository.existsByUserIdAndStatus(10L, VerificationStatus.APPROVED)).thenReturn(true);
        when(bookingRequestRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(booking));
        when(userRepository.findAllByIdInOrderByIdAscForUpdate(List.of(10L, 20L))).thenReturn(List.of(doctor, booking.getPatient()));
        when(bookingRequestRepository.existsByDoctorIdAndScheduledAtAndStatusInAndIdNot(
                eq(10L),
                eq(scheduledAt),
                eq(List.of(BookingStatus.APPROVED, BookingStatus.ACTIVE, BookingStatus.RESTRICTED)),
                eq(1L)
        )).thenReturn(true);

        BadRequestException ex = assertThrows(BadRequestException.class, () -> bookingService.confirmSchedule(1L, request));
        assertEquals("Bác sĩ đã có lịch hẹn khác vào thời gian này.", ex.getMessage());

        InOrder inOrder = inOrder(userRepository, bookingRequestRepository);
        inOrder.verify(userRepository).findAllByIdInOrderByIdAscForUpdate(List.of(10L, 20L));
        inOrder.verify(bookingRequestRepository).existsByDoctorIdAndScheduledAtAndStatusInAndIdNot(
                eq(10L), eq(scheduledAt), eq(List.of(BookingStatus.APPROVED, BookingStatus.ACTIVE, BookingStatus.RESTRICTED)), eq(1L)
        );

        verifyNoInteractions(appointmentRepository);
        verify(bookingRequestRepository, never()).save(any());
    }

    @Test
    void confirmSchedule_succeedsWhenNoConflict() {
        User doctor = doctor();
        BookingRequest booking = pendingBooking(doctor, BookingRequestType.OFFLINE_CLINIC);
        Instant scheduledAt = Instant.now().plusSeconds(3600);

        ConfirmBookingScheduleRequest request = new ConfirmBookingScheduleRequest();
        request.setScheduledAt(scheduledAt);
        request.setConfirmedLocation("Room 101");

        when(familySecurityUtil.getCurrentUser()).thenReturn(doctor);
        when(doctorVerificationRepository.existsByUserIdAndStatus(10L, VerificationStatus.APPROVED)).thenReturn(true);
        when(bookingRequestRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(booking));
        when(userRepository.findAllByIdInOrderByIdAscForUpdate(List.of(10L, 20L))).thenReturn(List.of(doctor, booking.getPatient()));
        when(bookingRequestRepository.existsByDoctorIdAndScheduledAtAndStatusInAndIdNot(
                eq(10L),
                eq(scheduledAt),
                eq(List.of(BookingStatus.APPROVED, BookingStatus.ACTIVE, BookingStatus.RESTRICTED)),
                eq(1L)
        )).thenReturn(false);
        when(appointmentRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(bookingRequestRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(doctorVerificationRepository.findByUserId(10L)).thenReturn(Optional.empty());

        BookingResponse response = bookingService.confirmSchedule(1L, request);

        assertNotNull(response);
        assertEquals(BookingStatus.APPROVED, booking.getStatus());
        assertEquals(scheduledAt, booking.getScheduledAt());
        verify(appointmentRepository).save(any());
        verify(bookingRequestRepository).save(booking);
        verify(notificationService).createNotificationForUser(eq(booking.getPatient()), anyString(), anyString(), eq(NotificationType.APPOINTMENT), eq("BOOKING_REQUEST"), eq(1L));
    }

    @Test
    void confirmSchedule_allowsSlotWhenExistingBookingIsCancelledOrCompleted() {
        User doctor = doctor();
        BookingRequest booking = pendingBooking(doctor, BookingRequestType.OFFLINE_CLINIC);
        Instant scheduledAt = Instant.now().plusSeconds(3600);

        ConfirmBookingScheduleRequest request = new ConfirmBookingScheduleRequest();
        request.setScheduledAt(scheduledAt);
        request.setConfirmedLocation("Room 102");

        when(familySecurityUtil.getCurrentUser()).thenReturn(doctor);
        when(doctorVerificationRepository.existsByUserIdAndStatus(10L, VerificationStatus.APPROVED)).thenReturn(true);
        when(bookingRequestRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(booking));
        when(userRepository.findAllByIdInOrderByIdAscForUpdate(List.of(10L, 20L))).thenReturn(List.of(doctor, booking.getPatient()));
        when(bookingRequestRepository.existsByDoctorIdAndScheduledAtAndStatusInAndIdNot(
                eq(10L),
                eq(scheduledAt),
                eq(List.of(BookingStatus.APPROVED, BookingStatus.ACTIVE, BookingStatus.RESTRICTED)),
                eq(1L)
        )).thenReturn(false);
        when(appointmentRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(bookingRequestRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(doctorVerificationRepository.findByUserId(10L)).thenReturn(Optional.empty());

        BookingResponse response = bookingService.confirmSchedule(1L, request);

        assertNotNull(response);
        assertEquals(BookingStatus.APPROVED, booking.getStatus());
    }

    @Test
    void confirmSchedule_allowsReschedulingSameBookingWithoutSelfConflict() {
        User doctor = doctor();
        BookingRequest booking = pendingBooking(doctor, BookingRequestType.OFFLINE_CLINIC);
        booking.setStatus(BookingStatus.APPROVED);
        Instant newScheduledAt = Instant.now().plusSeconds(7200);

        ConfirmBookingScheduleRequest request = new ConfirmBookingScheduleRequest();
        request.setScheduledAt(newScheduledAt);
        request.setConfirmedLocation("Room 103");

        when(familySecurityUtil.getCurrentUser()).thenReturn(doctor);
        when(doctorVerificationRepository.existsByUserIdAndStatus(10L, VerificationStatus.APPROVED)).thenReturn(true);
        when(bookingRequestRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(booking));
        when(userRepository.findAllByIdInOrderByIdAscForUpdate(List.of(10L, 20L))).thenReturn(List.of(doctor, booking.getPatient()));
        when(bookingRequestRepository.existsByDoctorIdAndScheduledAtAndStatusInAndIdNot(
                eq(10L),
                eq(newScheduledAt),
                eq(List.of(BookingStatus.APPROVED, BookingStatus.ACTIVE, BookingStatus.RESTRICTED)),
                eq(1L)
        )).thenReturn(false);
        when(appointmentRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(bookingRequestRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(doctorVerificationRepository.findByUserId(10L)).thenReturn(Optional.empty());

        BookingResponse response = bookingService.confirmSchedule(1L, request);

        assertNotNull(response);
        assertEquals(newScheduledAt, booking.getScheduledAt());
    }

    @Test
    void getAvailableDoctors_returnsOnlyActiveApprovedDoctors() {
        User activeDoctor = doctor();
        activeDoctor.setIsActive(true);

        User inactiveDoctor = doctor();
        inactiveDoctor.setId(11L);
        inactiveDoctor.setEmail("inactive@example.com");
        inactiveDoctor.setIsActive(false);

        User nonDoctor = doctor();
        nonDoctor.setId(12L);
        nonDoctor.setEmail("user@example.com");
        nonDoctor.setRole(Role.USER);
        nonDoctor.setIsActive(true);

        when(doctorVerificationRepository.findAllByStatusOrderByUpdatedAtDesc(VerificationStatus.APPROVED))
                .thenReturn(List.of(
                        approvedVerification(activeDoctor, "CERT-123456"),
                        approvedVerification(inactiveDoctor, "CERT-INACTIVE"),
                        approvedVerification(nonDoctor, "CERT-USER")
                ));

        List<DoctorSummaryResponse> response = bookingService.getAvailableDoctors();

        assertEquals(1, response.size());
        assertEquals(10L, response.get(0).getId());
        assertEquals("*******3456", response.get(0).getCertificationNumber());
    }

    @Test
    void getDoctorBookings_rejectsDoctorWithoutApprovedVerification() {
        User doctor = doctor();
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(doctor.getEmail(), null, List.of())
        );

        when(userRepository.findByEmail("doctor@example.com")).thenReturn(Optional.of(doctor));
        when(doctorVerificationRepository.existsByUserIdAndStatus(10L, VerificationStatus.APPROVED)).thenReturn(false);

        assertThrows(AccessDeniedException.class, () -> bookingService.getDoctorBookings());

        verify(bookingRequestRepository, never()).findAllByDoctorIdOrderByCreatedAtDescIdDesc(any());
    }

    @Test
    void getPatientBookings_batchesDoctorVerificationLookups() {
        User patient = User.builder()
                .email("patient@example.com")
                .fullName("Patient")
                .role(Role.USER)
                .build();
        patient.setId(20L);
        User secondDoctor = doctor();
        secondDoctor.setId(11L);
        secondDoctor.setEmail("second-doctor@example.com");

        BookingRequest first = pendingBooking(doctor(), BookingRequestType.ONLINE_CHAT);
        first.setId(1L);
        BookingRequest second = pendingBooking(secondDoctor, BookingRequestType.OFFLINE_CLINIC);
        second.setId(2L);

        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(patient.getEmail(), null, List.of())
        );
        when(userRepository.findByEmail(patient.getEmail())).thenReturn(Optional.of(patient));
        when(bookingRequestRepository.findAllByPatientIdOrderByCreatedAtDescIdDesc(20L))
                .thenReturn(List.of(first, second));
        when(doctorVerificationRepository.findAllByUserIdIn(List.of(10L, 11L)))
                .thenReturn(List.of(
                        approvedVerification(first.getDoctor(), "CERT-DOCTOR"),
                        approvedVerification(secondDoctor, "CERT-SECOND")
                ));

        List<BookingResponse> response = bookingService.getPatientBookings();

        assertEquals(2, response.size());
        assertEquals("Pediatrics", response.get(0).getDoctorSpecialty());
        assertEquals("Pediatrics", response.get(1).getDoctorSpecialty());
        verify(doctorVerificationRepository).findAllByUserIdIn(List.of(10L, 11L));
        verify(doctorVerificationRepository, never()).findByUserId(any());
    }

    @Test
    void getPatientBookingsPage_mapsPageAndPreservesCount() {
        User patient = User.builder()
                .email("patient@example.com")
                .fullName("Patient")
                .role(Role.USER)
                .build();
        patient.setId(20L);
        BookingRequest booking = pendingBooking(doctor(), BookingRequestType.ONLINE_CHAT);
        booking.setId(7L);

        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(patient.getEmail(), null, List.of())
        );
        when(userRepository.findByEmail(patient.getEmail())).thenReturn(Optional.of(patient));
        when(bookingRequestRepository.findPageByPatientIdOrderByCreatedAtDescIdDesc(
                eq(20L), any(PageRequest.class)))
                .thenReturn(new PageImpl<>(List.of(booking), PageRequest.of(1, 1), 3));
        when(doctorVerificationRepository.findAllByUserIdIn(List.of(10L)))
                .thenReturn(List.of(approvedVerification(booking.getDoctor(), "CERT-DOCTOR")));

        PageResponse<BookingResponse> response = bookingService.getPatientBookingsPage(PageRequest.of(1, 1));

        assertEquals(1, response.getContent().size());
        assertEquals(1, response.getPage());
        assertEquals(1, response.getSize());
        assertEquals(3, response.getTotalElements());
        assertEquals(3, response.getTotalPages());
        assertEquals(7L, response.getContent().get(0).getId());
        verify(doctorVerificationRepository).findAllByUserIdIn(List.of(10L));
    }

    @Test
    void getDoctorBookingsPage_rejectsUnapprovedDoctorBeforePageQuery() {
        User doctor = doctor();
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(doctor.getEmail(), null, List.of())
        );
        when(userRepository.findByEmail(doctor.getEmail())).thenReturn(Optional.of(doctor));
        when(doctorVerificationRepository.existsByUserIdAndStatus(10L, VerificationStatus.APPROVED))
                .thenReturn(false);

        assertThrows(AccessDeniedException.class,
                () -> bookingService.getDoctorBookingsPage(PageRequest.of(0, 30)));

        verify(bookingRequestRepository, never())
                .findPageByDoctorIdOrderByCreatedAtDescIdDesc(any(), any());
    }

    @Test
    void getAvailableDoctorsPage_mapsOnlyDatabaseFilteredResultsAndPreservesCount() {
        User doctor = doctor();
        DoctorVerification verification = approvedVerification(doctor, "CERT-123456");
        when(doctorVerificationRepository.findPageByStatusAndUserRoleAndUserActive(
                eq(VerificationStatus.APPROVED), eq(Role.DOCTOR), any(PageRequest.class)))
                .thenReturn(new PageImpl<>(
                        List.of(verification), PageRequest.of(0, 1), 4));

        PageResponse<DoctorSummaryResponse> response =
                bookingService.getAvailableDoctorsPage(PageRequest.of(0, 1));

        assertEquals(1, response.getContent().size());
        assertEquals(4, response.getTotalElements());
        assertEquals(4, response.getTotalPages());
        assertEquals(10L, response.getContent().get(0).getId());
        assertEquals("*******3456", response.getContent().get(0).getCertificationNumber());
    }
    @Test
    void approveBooking_notifiesPatientWhenOnlineChatIsAccepted() {
        User doctor = doctor();
        BookingRequest booking = pendingBooking(doctor, BookingRequestType.ONLINE_CHAT);
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(doctor.getEmail(), null, List.of())
        );

        when(userRepository.findByEmail("doctor@example.com")).thenReturn(Optional.of(doctor));
        when(doctorVerificationRepository.existsByUserIdAndStatus(10L, VerificationStatus.APPROVED)).thenReturn(true);
        when(bookingRequestRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(booking));
        when(bookingRequestRepository.findFirstByPatientIdAndDoctorIdAndRequestTypeAndStatusInOrderByCreatedAtDescIdDesc(
                eq(20L),
                eq(10L),
                eq(BookingRequestType.ONLINE_CHAT),
                any()
        )).thenReturn(Optional.empty());
        when(bookingRequestRepository.save(booking)).thenReturn(booking);
        when(doctorVerificationRepository.findByUserId(10L)).thenReturn(Optional.empty());

        bookingService.approveBooking(1L);

        assertEquals(BookingStatus.APPROVED, booking.getStatus());
        verify(notificationService).createNotificationForUser(
                eq(booking.getPatient()),
                contains("chấp nhận"),
                contains("Doctor"),
                eq(NotificationType.APPOINTMENT),
                eq("BOOKING_REQUEST"),
                eq(1L)
        );
    }

    @Test
    void cancelBooking_rejectsRejectedBookingBeforeMutation() {
        User doctor = doctor();
        BookingRequest booking = pendingBooking(doctor, BookingRequestType.OFFLINE_CLINIC);
        booking.setStatus(BookingStatus.REJECTED);
        User patient = booking.getPatient();
        CancelBookingRequest request = new CancelBookingRequest();

        when(familySecurityUtil.getCurrentUser()).thenReturn(patient);
        when(bookingRequestRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(booking));

        assertThrows(BadRequestException.class, () -> bookingService.cancelBooking(1L, request));

        verify(bookingRequestRepository, never()).save(any());
        verifyNoInteractions(appointmentRepository, notificationService);
    }

    @Test
    void cancelBooking_whenAlreadyCancelled_isIdempotent() {
        User doctor = doctor();
        BookingRequest booking = pendingBooking(doctor, BookingRequestType.OFFLINE_CLINIC);
        booking.setStatus(BookingStatus.CANCELLED);
        User patient = booking.getPatient();
        CancelBookingRequest request = new CancelBookingRequest();

        when(familySecurityUtil.getCurrentUser()).thenReturn(patient);
        when(bookingRequestRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(booking));

        bookingService.cancelBooking(1L, request);

        verify(bookingRequestRepository, never()).save(any());
        verifyNoInteractions(appointmentRepository, notificationService);
    }

    @Test
    void cancelBooking_rejectsOversizedReasonBeforeAuthenticationOrRepositoryAccess() {
        CancelBookingRequest request = new CancelBookingRequest();
        request.setCancellationReason("x".repeat(2001));

        assertThrows(BadRequestException.class, () -> bookingService.cancelBooking(1L, request));

        verifyNoInteractions(
                bookingRequestRepository,
                userRepository,
                appointmentRepository,
                familySecurityUtil,
                notificationService
        );
    }

    @Test
    void cancelBooking_normalizesOptionalReasonBeforePersisting() {
        User doctor = doctor();
        BookingRequest booking = pendingBooking(doctor, BookingRequestType.OFFLINE_CLINIC);
        User patient = booking.getPatient();
        CancelBookingRequest request = new CancelBookingRequest();
        request.setCancellationReason("  Không còn nhu cầu  ");

        when(familySecurityUtil.getCurrentUser()).thenReturn(patient);
        when(bookingRequestRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(booking));
        when(bookingRequestRepository.save(booking)).thenReturn(booking);

        bookingService.cancelBooking(1L, request);

        assertEquals("Không còn nhu cầu", booking.getCancellationReason());
        verify(notificationService).createNotificationForUser(any(), anyString(), anyString(), any(), anyString(), eq(1L));
    }

    @Test
    void confirmSchedule_rejectsOversizedConfirmationFieldsBeforeAuthenticationOrRepositoryAccess() {
        ConfirmBookingScheduleRequest request = new ConfirmBookingScheduleRequest();
        request.setScheduledAt(Instant.now().plusSeconds(3600));
        request.setConfirmedLocation("x".repeat(301));

        assertThrows(BadRequestException.class, () -> bookingService.confirmSchedule(1L, request));

        request.setConfirmedLocation("Clinic");
        request.setConfirmedNote("x".repeat(2001));
        assertThrows(BadRequestException.class, () -> bookingService.confirmSchedule(1L, request));

        verifyNoInteractions(
                bookingRequestRepository,
                userRepository,
                appointmentRepository,
                familySecurityUtil,
                notificationService
        );
    }

    @Test
    void completeConsultation_rejectsCancelledBookingBeforeAppointmentMutation() {
        User doctor = doctor();
        BookingRequest booking = pendingBooking(doctor, BookingRequestType.ONLINE_CHAT);
        booking.setStatus(BookingStatus.CANCELLED);

        when(userRepository.findByEmail("doctor@example.com")).thenReturn(Optional.of(doctor));
        when(doctorVerificationRepository.existsByUserIdAndStatus(10L, VerificationStatus.APPROVED)).thenReturn(true);
        when(bookingRequestRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(booking));
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(doctor.getEmail(), null, List.of())
        );

        assertThrows(BadRequestException.class, () -> bookingService.completeConsultation(1L));

        verify(bookingRequestRepository, never()).save(any());
        verifyNoInteractions(appointmentRepository, notificationService);
    }

    @Test
    void completeConsultation_rejectsPendingBookingBeforeAppointmentMutation() {
        User doctor = doctor();
        BookingRequest booking = pendingBooking(doctor, BookingRequestType.ONLINE_CHAT);

        when(userRepository.findByEmail("doctor@example.com")).thenReturn(Optional.of(doctor));
        when(doctorVerificationRepository.existsByUserIdAndStatus(10L, VerificationStatus.APPROVED)).thenReturn(true);
        when(bookingRequestRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(booking));
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(doctor.getEmail(), null, List.of())
        );

        assertThrows(BadRequestException.class, () -> bookingService.completeConsultation(1L));

        verify(bookingRequestRepository, never()).save(any());
        verifyNoInteractions(appointmentRepository, notificationService);
    }

    @Test
    void createBookingRequest_requiresWriteAccessForHealthProfile() {
        User patient = User.builder()
                .email("patient@example.com")
                .fullName("Patient")
                .role(Role.USER)
                .build();
        patient.setId(20L);
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(patient.getEmail(), null, List.of())
        );

        CreateBookingRequest request = new CreateBookingRequest();
        request.setDoctorId(10L);
        request.setHealthProfileId(50L);
        request.setRequestType(BookingRequestType.ONLINE_CHAT);
        request.setNote("Need online consultation");

        when(userRepository.findByEmail("patient@example.com")).thenReturn(Optional.of(patient));
        org.mockito.Mockito.doThrow(new AccessDeniedException("read-only profile"))
                .when(familySecurityUtil).checkCanWriteHealthProfile(50L);

        assertThrows(AccessDeniedException.class, () -> bookingService.createBookingRequest(request));

        verify(familySecurityUtil).checkCanWriteHealthProfile(50L);
        verify(familySecurityUtil, never()).checkCanReadHealthProfile(50L);
        verifyNoInteractions(healthProfileRepository, bookingRequestRepository, notificationService);
    }

    @Test
    void createBookingRequest_rejectsInvalidContractFieldsBeforeAuthenticationOrRepositoryAccess() {
        CreateBookingRequest invalidDoctor = validCreateRequest();
        invalidDoctor.setDoctorId(0L);
        CreateBookingRequest invalidProfile = validCreateRequest();
        invalidProfile.setHealthProfileId(0L);
        CreateBookingRequest missingType = validCreateRequest();
        missingType.setRequestType(null);
        CreateBookingRequest blankNote = validCreateRequest();
        blankNote.setNote("  ");
        CreateBookingRequest oversizedNote = validCreateRequest();
        oversizedNote.setNote("x".repeat(2001));
        CreateBookingRequest oversizedPreferredTime = validCreateRequest();
        oversizedPreferredTime.setPreferredTimeNote("x".repeat(301));

        assertAll(
                () -> assertThrows(BadRequestException.class, () -> bookingService.createBookingRequest(invalidDoctor)),
                () -> assertThrows(BadRequestException.class, () -> bookingService.createBookingRequest(invalidProfile)),
                () -> assertThrows(BadRequestException.class, () -> bookingService.createBookingRequest(missingType)),
                () -> assertThrows(BadRequestException.class, () -> bookingService.createBookingRequest(blankNote)),
                () -> assertThrows(BadRequestException.class, () -> bookingService.createBookingRequest(oversizedNote)),
                () -> assertThrows(BadRequestException.class, () -> bookingService.createBookingRequest(oversizedPreferredTime))
        );

        verifyNoInteractions(
                bookingRequestRepository,
                userRepository,
                healthProfileRepository,
                doctorVerificationRepository,
                consultationThreadRepository,
                familySecurityUtil,
                notificationService
        );
    }

    private CreateBookingRequest validCreateRequest() {
        CreateBookingRequest request = new CreateBookingRequest();
        request.setDoctorId(10L);
        request.setHealthProfileId(50L);
        request.setRequestType(BookingRequestType.ONLINE_CHAT);
        request.setNote("Need online consultation");
        return request;
    }

    @Test
    void createBookingRequest_acquiresUserLocksInAscendingOrderBeforeDuplicateCheckAndFlushesSave() {
        User doctor = doctor();
        doctor.setIsActive(true);
        User patient = User.builder()
                .email("patient@example.com")
                .fullName("Patient")
                .role(Role.USER)
                .build();
        patient.setId(20L);

        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(patient.getEmail(), null, List.of())
        );

        CreateBookingRequest request = new CreateBookingRequest();
        request.setDoctorId(10L);
        request.setHealthProfileId(50L);
        request.setRequestType(BookingRequestType.ONLINE_CHAT);
        request.setNote("Need online consultation");

        HealthProfile profile = HealthProfile.builder().fullName("Child Profile").build();
        profile.setId(50L);

        when(userRepository.findByEmail("patient@example.com")).thenReturn(Optional.of(patient));
        when(healthProfileRepository.findByIdAndDeletedAtIsNull(50L)).thenReturn(Optional.of(profile));
        when(userRepository.findAllByIdInOrderByIdAscForUpdate(List.of(10L, 20L))).thenReturn(List.of(doctor, patient));
        when(doctorVerificationRepository.existsByUserIdAndStatus(10L, VerificationStatus.APPROVED)).thenReturn(true);
        when(bookingRequestRepository.findFirstByPatientIdAndDoctorIdAndRequestTypeAndStatusInOrderByCreatedAtDescIdDesc(
                eq(20L), eq(10L), eq(BookingRequestType.ONLINE_CHAT), any()
        )).thenReturn(Optional.empty());
        when(consultationThreadRepository.findByPatientAndDoctor(patient, doctor)).thenReturn(Optional.empty());
        when(consultationThreadRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(bookingRequestRepository.saveAndFlush(any(BookingRequest.class))).thenAnswer(invocation -> {
            BookingRequest b = invocation.getArgument(0);
            b.setId(100L);
            return b;
        });

        BookingResponse response = bookingService.createBookingRequest(request);

        assertNotNull(response);
        assertEquals(100L, response.getId());

        InOrder inOrder = inOrder(userRepository, doctorVerificationRepository, bookingRequestRepository, notificationService);
        inOrder.verify(userRepository).findAllByIdInOrderByIdAscForUpdate(List.of(10L, 20L));
        inOrder.verify(doctorVerificationRepository).existsByUserIdAndStatus(10L, VerificationStatus.APPROVED);
        inOrder.verify(bookingRequestRepository).findFirstByPatientIdAndDoctorIdAndRequestTypeAndStatusInOrderByCreatedAtDescIdDesc(
                eq(20L), eq(10L), eq(BookingRequestType.ONLINE_CHAT), any()
        );
        inOrder.verify(bookingRequestRepository).saveAndFlush(any(BookingRequest.class));
        inOrder.verify(notificationService).createNotificationForUser(
                eq(doctor),
                anyString(),
                contains("Child Profile"),
                eq(NotificationType.APPOINTMENT),
                eq("BOOKING_REQUEST"),
                eq(100L)
        );
    }

    @Test
    void createBookingRequest_whenDuplicateActiveOnlineConsultationExists_throwsStructuredExceptionWithoutSaveOrNotification() {
        User doctor = doctor();
        doctor.setIsActive(true);
        User patient = User.builder()
                .email("patient@example.com")
                .fullName("Patient")
                .role(Role.USER)
                .build();
        patient.setId(5L); // patient ID < doctor ID -> ordered [5L, 10L]

        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(patient.getEmail(), null, List.of())
        );

        CreateBookingRequest request = new CreateBookingRequest();
        request.setDoctorId(10L);
        request.setHealthProfileId(50L);
        request.setRequestType(BookingRequestType.ONLINE_CHAT);
        request.setNote("Need another consultation");

        HealthProfile profile = HealthProfile.builder().fullName("Child Profile").build();
        profile.setId(50L);

        BookingRequest activeBooking = pendingBooking(doctor, BookingRequestType.ONLINE_CHAT);
        activeBooking.setId(88L);
        activeBooking.setStatus(BookingStatus.ACTIVE);

        when(userRepository.findByEmail("patient@example.com")).thenReturn(Optional.of(patient));
        when(healthProfileRepository.findByIdAndDeletedAtIsNull(50L)).thenReturn(Optional.of(profile));
        when(userRepository.findAllByIdInOrderByIdAscForUpdate(List.of(5L, 10L))).thenReturn(List.of(patient, doctor));
        when(doctorVerificationRepository.existsByUserIdAndStatus(10L, VerificationStatus.APPROVED)).thenReturn(true);
        when(bookingRequestRepository.findFirstByPatientIdAndDoctorIdAndRequestTypeAndStatusInOrderByCreatedAtDescIdDesc(
                eq(5L), eq(10L), eq(BookingRequestType.ONLINE_CHAT), any()
        )).thenReturn(Optional.of(activeBooking));

        DuplicateActiveConsultationException ex = assertThrows(
                DuplicateActiveConsultationException.class,
                () -> bookingService.createBookingRequest(request)
        );

        assertEquals(88L, ex.getExistingBookingId());
        assertEquals(BookingStatus.ACTIVE, ex.getStatus());

        verify(bookingRequestRepository, never()).save(any());
        verify(bookingRequestRepository, never()).saveAndFlush(any());
        verifyNoInteractions(notificationService);
    }

    @Test
    void getConsultationInbox_batchesLatestBookingsPerThread() {
        User doctor = doctor();
        User patient = User.builder()
                .email("patient@example.com")
                .fullName("Patient")
                .role(Role.USER)
                .build();
        patient.setId(20L);

        ConsultationThread firstThread = ConsultationThread.builder()
                .patient(patient)
                .doctor(doctor)
                .build();
        firstThread.setId(100L);
        ConsultationThread secondThread = ConsultationThread.builder()
                .patient(patient)
                .doctor(doctor)
                .build();
        secondThread.setId(101L);

        BookingRequest latestFirst = pendingBooking(doctor, BookingRequestType.ONLINE_CHAT);
        latestFirst.setId(2L);
        latestFirst.setStatus(BookingStatus.ACTIVE);
        latestFirst.setThread(firstThread);
        BookingRequest olderFirst = pendingBooking(doctor, BookingRequestType.ONLINE_CHAT);
        olderFirst.setId(1L);
        olderFirst.setStatus(BookingStatus.APPROVED);
        olderFirst.setThread(firstThread);
        BookingRequest latestSecond = pendingBooking(doctor, BookingRequestType.ONLINE_CHAT);
        latestSecond.setId(3L);
        latestSecond.setStatus(BookingStatus.COMPLETED);
        latestSecond.setThread(secondThread);

        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(doctor.getEmail(), null, List.of())
        );
        when(userRepository.findByEmail(doctor.getEmail())).thenReturn(Optional.of(doctor));
        when(consultationThreadRepository.findAllByPatientIdOrDoctorId(doctor.getId(), doctor.getId()))
                .thenReturn(List.of(firstThread, secondThread));
        when(bookingRequestRepository.findAllByThreadIdInAndRequestTypeAndStatusInOrderByCreatedAtDescIdDesc(
                eq(List.of(100L, 101L)),
                eq(BookingRequestType.ONLINE_CHAT),
                any()
        )).thenReturn(List.of(latestFirst, olderFirst, latestSecond));

        List<ConsultationThreadInboxResponse> response = bookingService.getConsultationInbox();

        assertEquals(2, response.size());
        assertEquals(2L, response.get(0).getLatestBookingId());
        assertEquals(BookingStatus.ACTIVE, response.get(0).getStatus());
        assertEquals(3L, response.get(1).getLatestBookingId());
        assertEquals(BookingStatus.COMPLETED, response.get(1).getStatus());
        verify(bookingRequestRepository, never()).findFirstByThreadIdAndRequestTypeAndStatusInOrderByCreatedAtDescIdDesc(
                any(), any(), any()
        );
    }

    @Test
    void getConsultationInboxPage_preservesEligibleThreadCountAndLatestBooking() {
        User doctor = doctor();
        User patient = User.builder()
                .email("patient@example.com")
                .fullName("Patient")
                .role(Role.USER)
                .build();
        patient.setId(20L);
        ConsultationThread thread = ConsultationThread.builder()
                .patient(patient)
                .doctor(doctor)
                .build();
        thread.setId(100L);

        BookingRequest latest = pendingBooking(doctor, BookingRequestType.ONLINE_CHAT);
        latest.setId(2L);
        latest.setStatus(BookingStatus.ACTIVE);
        latest.setThread(thread);

        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(doctor.getEmail(), null, List.of())
        );
        when(userRepository.findByEmail(doctor.getEmail())).thenReturn(Optional.of(doctor));
        when(consultationThreadRepository.findPageByParticipantIdAndBookingStatusIn(
                eq(doctor.getId()), eq(BookingRequestType.ONLINE_CHAT), any(), any(PageRequest.class)))
                .thenReturn(new PageImpl<>(List.of(thread), PageRequest.of(0, 1), 4));
        when(bookingRequestRepository.findAllByThreadIdInAndRequestTypeAndStatusInOrderByCreatedAtDescIdDesc(
                eq(List.of(100L)), eq(BookingRequestType.ONLINE_CHAT), any()))
                .thenReturn(List.of(latest));

        PageResponse<ConsultationThreadInboxResponse> response =
                bookingService.getConsultationInboxPage(PageRequest.of(0, 1));

        assertEquals(1, response.getContent().size());
        assertEquals(4, response.getTotalElements());
        assertEquals(4, response.getTotalPages());
        assertEquals(2L, response.getContent().get(0).getLatestBookingId());
        assertEquals(BookingStatus.ACTIVE, response.getContent().get(0).getStatus());
    }
    @Test
    void newBookingRequest_defaultsVersionToZeroForOptimisticLocking() {
        assertEquals(0L, pendingBooking(doctor(), BookingRequestType.ONLINE_CHAT).getVersion());
    }

    private static User doctor() {
        User doctor = User.builder()
                .email("doctor@example.com")
                .fullName("Doctor")
                .role(Role.DOCTOR)
                .build();
        doctor.setId(10L);
        return doctor;
    }

    private static BookingRequest pendingBooking(User doctor, BookingRequestType type) {
        User patient = User.builder()
                .email("patient@example.com")
                .fullName("Patient")
                .role(Role.USER)
                .build();
        patient.setId(20L);

        BookingRequest booking = BookingRequest.builder()
                .patient(patient)
                .doctor(doctor)
                .requestType(type)
                .status(BookingStatus.PENDING)
                .note("Need help")
                .build();
        booking.setId(1L);
        return booking;
    }

    private static DoctorVerification approvedVerification(User user, String certificationNumber) {
        return DoctorVerification.builder()
                .user(user)
                .certificationNumber(certificationNumber)
                .specialty("Pediatrics")
                .hospitalName("MediCare Clinic")
                .status(VerificationStatus.APPROVED)
                .build();
    }
}
