package com.medicare.backend.features.booking.service.impl;

import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.features.appointment.repository.AppointmentRepository;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.auth.repository.UserRepository;
import com.medicare.backend.features.booking.dto.request.ConfirmBookingScheduleRequest;
import com.medicare.backend.features.booking.dto.request.CreateBookingRequest;
import com.medicare.backend.features.booking.dto.request.DeclineRescheduleRequest;
import com.medicare.backend.features.booking.dto.request.RescheduleBookingRequest;
import com.medicare.backend.features.booking.entity.BookingRequest;
import com.medicare.backend.features.booking.enums.BookingRequestType;
import com.medicare.backend.features.booking.enums.BookingStatus;
import com.medicare.backend.features.booking.repository.BookingRequestRepository;
import com.medicare.backend.features.booking.repository.ConsultationThreadRepository;
import com.medicare.backend.features.doctorverification.enums.VerificationStatus;
import com.medicare.backend.features.doctorverification.repository.DoctorVerificationRepository;
import com.medicare.backend.features.doctorverification.service.DoctorCredentialPolicy;
import com.medicare.backend.features.family.repository.FamilyRepository;
import com.medicare.backend.features.family.util.FamilySecurityUtil;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import com.medicare.backend.features.healthprofile.repository.HealthProfileRepository;
import com.medicare.backend.features.notification.service.NotificationService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class BookingRescheduleAndCapacityTest {

    @Mock private BookingRequestRepository bookingRepository;
    @Mock private ConsultationThreadRepository consultationThreadRepository;
    @Mock private UserRepository userRepository;
    @Mock private DoctorVerificationRepository doctorVerificationRepository;
    @Mock private DoctorCredentialPolicy doctorCredentialPolicy;
    @Mock private HealthProfileRepository healthProfileRepository;
    @Mock private AppointmentRepository appointmentRepository;
    @Mock private FamilySecurityUtil familySecurityUtil;
    @Mock private FamilyRepository familyRepository;
    @Mock private NotificationService notificationService;

    @InjectMocks private BookingServiceImpl service;

    private User patient;
    private User doctor;
    private BookingRequest booking;

    @BeforeEach
    void setUp() {
        patient = user(11L, "patient@example.test", Role.USER);
        doctor = user(22L, "doctor@example.test", Role.DOCTOR);
        booking = BookingRequest.builder()
                .patient(patient)
                .doctor(doctor)
                .requestType(BookingRequestType.OFFLINE_CLINIC)
                .status(BookingStatus.APPROVED)
                .note("Synthetic test booking")
                .scheduledAt(Instant.now().plusSeconds(172800))
                .confirmedLocation("Synthetic clinic")
                .build();
        booking.setId(42L);
        when(bookingRepository.findByIdForUpdate(42L)).thenReturn(Optional.of(booking));
        when(bookingRepository.save(any(BookingRequest.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(userRepository.findAllByIdInOrderByIdAscForUpdate(anyCollection())).thenReturn(List.of(patient, doctor));
        when(doctorVerificationRepository.findByUserId(anyLong())).thenReturn(Optional.empty());
        when(doctorVerificationRepository.existsByUserIdAndStatus(doctor.getId(), VerificationStatus.APPROVED))
                .thenReturn(true);
        when(doctorCredentialPolicy.isEligibleDoctor(doctor)).thenReturn(true);
    }

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void patientRescheduleKeepsConfirmedTimeUntilDoctorAccepts() {
        authenticate(patient.getEmail());
        when(userRepository.findByEmail(patient.getEmail())).thenReturn(Optional.of(patient));
        Instant confirmedTime = booking.getScheduledAt();
        Instant proposedTime = Instant.now().plusSeconds(259200);
        when(bookingRepository.countByDoctorIdAndRequestTypeAndStatusInAndScheduledAtGreaterThanEqualAndScheduledAtLessThanAndIdNot(
                eq(doctor.getId()), eq(BookingRequestType.OFFLINE_CLINIC), anyCollection(), any(), any(), eq(booking.getId())))
                .thenReturn(0L);
        when(bookingRepository.existsByDoctorIdAndScheduledAtAndStatusInAndIdNot(
                doctor.getId(), proposedTime, List.of(BookingStatus.APPROVED, BookingStatus.ACTIVE, BookingStatus.RESTRICTED),
                booking.getId())).thenReturn(false);

        RescheduleBookingRequest request = new RescheduleBookingRequest();
        request.setScheduledAt(proposedTime);
        service.requestReschedule(booking.getId(), request);

        assertEquals(confirmedTime, booking.getScheduledAt());
        assertEquals(proposedTime, booking.getRescheduleRequestedAt());
        verify(appointmentRepository, never()).save(any());
    }

    @Test
    void anotherPatientCannotProposeRescheduleForBooking() {
        User otherPatient = user(12L, "other@example.test", Role.USER);
        authenticate(otherPatient.getEmail());
        when(userRepository.findByEmail(otherPatient.getEmail())).thenReturn(Optional.of(otherPatient));

        RescheduleBookingRequest request = new RescheduleBookingRequest();
        request.setScheduledAt(Instant.now().plusSeconds(259200));

        assertThrows(AccessDeniedException.class, () -> service.requestReschedule(booking.getId(), request));

        verify(bookingRepository, never()).save(any());
        verifyNoInteractions(appointmentRepository);
    }

    @Test
    void fullShiftRejectsPatientRescheduleAndLeavesConfirmedTimeUntouched() {
        authenticate(patient.getEmail());
        when(userRepository.findByEmail(patient.getEmail())).thenReturn(Optional.of(patient));
        Instant confirmedTime = booking.getScheduledAt();
        when(bookingRepository.countByDoctorIdAndRequestTypeAndStatusInAndScheduledAtGreaterThanEqualAndScheduledAtLessThanAndIdNot(
                eq(doctor.getId()), eq(BookingRequestType.OFFLINE_CLINIC), anyCollection(), any(), any(), eq(booking.getId())))
                .thenReturn(10L);
        RescheduleBookingRequest request = new RescheduleBookingRequest();
        request.setScheduledAt(Instant.now().plusSeconds(259200));

        assertThrows(BadRequestException.class, () -> service.requestReschedule(booking.getId(), request));

        assertEquals(confirmedTime, booking.getScheduledAt());
        assertNull(booking.getRescheduleRequestedAt());
        verify(bookingRepository, never()).save(any());
    }

    @Test
    void onlyBookingDoctorCanDeclineAndReasonIsReturned() {
        booking.setRescheduleRequestedAt(Instant.now().plusSeconds(259200));
        when(familySecurityUtil.getCurrentUser()).thenReturn(doctor);
        DeclineRescheduleRequest request = new DeclineRescheduleRequest();
        request.setReason("Patient requested a time outside clinic hours");

        var response = service.declineReschedule(booking.getId(), request);

        assertNull(booking.getRescheduleRequestedAt());
        assertEquals("Patient requested a time outside clinic hours", booking.getRescheduleDeclineReason());
        assertEquals(booking.getRescheduleDeclineReason(), response.getRescheduleDeclineReason());
    }

    @Test
    void doctorConfirmationAssignsQueueAndClearsRescheduleProposal() {
        Instant proposedTime = Instant.now().plusSeconds(259200);
        booking.setRescheduleRequestedAt(proposedTime);
        when(familySecurityUtil.getCurrentUser()).thenReturn(doctor);
        when(bookingRepository.existsByDoctorIdAndScheduledAtAndStatusInAndIdNot(
                doctor.getId(), proposedTime, List.of(BookingStatus.APPROVED, BookingStatus.ACTIVE, BookingStatus.RESTRICTED),
                booking.getId())).thenReturn(false);
        when(bookingRepository.countByDoctorIdAndRequestTypeAndStatusInAndScheduledAtGreaterThanEqualAndScheduledAtLessThanAndIdNot(
                eq(doctor.getId()), eq(BookingRequestType.OFFLINE_CLINIC), anyCollection(), any(), any(), eq(booking.getId())))
                .thenReturn(0L);
        when(bookingRepository.findAssignedQueueNumbers(eq(doctor.getId()), any(), any(), anyCollection(), eq(booking.getId())))
                .thenReturn(List.of());
        when(appointmentRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        ConfirmBookingScheduleRequest request = new ConfirmBookingScheduleRequest();
        request.setScheduledAt(proposedTime);
        request.setConfirmedLocation("Synthetic clinic");
        var response = service.confirmSchedule(booking.getId(), request);

        assertEquals(proposedTime, booking.getScheduledAt());
        assertNull(booking.getRescheduleRequestedAt());
        assertEquals(1, booking.getQueueNumber());
        assertEquals(1, response.getQueueNumber());
        verify(userRepository).findAllByIdInOrderByIdAscForUpdate(anyCollection());
    }

    @Test
    void fullShiftRejectsDoctorConfirmationBeforeAppointmentWrite() {
        when(familySecurityUtil.getCurrentUser()).thenReturn(doctor);
        Instant scheduledAt = Instant.now().plusSeconds(259200);
        when(bookingRepository.existsByDoctorIdAndScheduledAtAndStatusInAndIdNot(
                doctor.getId(), scheduledAt, List.of(BookingStatus.APPROVED, BookingStatus.ACTIVE, BookingStatus.RESTRICTED),
                booking.getId())).thenReturn(false);
        when(bookingRepository.countByDoctorIdAndRequestTypeAndStatusInAndScheduledAtGreaterThanEqualAndScheduledAtLessThanAndIdNot(
                eq(doctor.getId()), eq(BookingRequestType.OFFLINE_CLINIC), anyCollection(), any(), any(), eq(booking.getId())))
                .thenReturn(10L);
        ConfirmBookingScheduleRequest request = new ConfirmBookingScheduleRequest();
        request.setScheduledAt(scheduledAt);
        request.setConfirmedLocation("Synthetic clinic");

        assertThrows(BadRequestException.class, () -> service.confirmSchedule(booking.getId(), request));

        verify(appointmentRepository, never()).save(any());
        verify(bookingRepository, never()).save(any());
    }

    @Test
    void createWithFullPreferredShiftDoesNotPersistPendingBooking() {
        authenticate(patient.getEmail());
        when(userRepository.findByEmail(patient.getEmail())).thenReturn(Optional.of(patient));
        when(healthProfileRepository.findByIdAndDeletedAtIsNull(70L))
                .thenReturn(Optional.of(HealthProfile.builder().fullName("Synthetic dependent").build()));
        when(userRepository.findAllByIdInOrderByIdAscForUpdate(anyCollection())).thenReturn(List.of(patient, doctor));
        when(bookingRepository.countByDoctorIdAndRequestTypeAndStatusInAndScheduledAtGreaterThanEqualAndScheduledAtLessThan(
                eq(doctor.getId()), eq(BookingRequestType.OFFLINE_CLINIC), anyCollection(), any(), any()))
                .thenReturn(10L);

        CreateBookingRequest request = new CreateBookingRequest();
        request.setDoctorId(doctor.getId());
        request.setHealthProfileId(70L);
        request.setRequestType(BookingRequestType.OFFLINE_CLINIC);
        request.setNote("Synthetic booking");
        request.setPreferredAt(Instant.now().plusSeconds(259200));

        assertThrows(BadRequestException.class, () -> service.createBookingRequest(request));

        verify(bookingRepository, never()).saveAndFlush(any());
    }

    private static User user(Long id, String email, Role role) {
        User user = new User();
        user.setId(id);
        user.setEmail(email);
        user.setFullName("Synthetic " + role.name());
        user.setRole(role);
        user.setIsActive(true);
        return user;
    }

    private static void authenticate(String email) {
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(email, null, List.of()));
    }
}
