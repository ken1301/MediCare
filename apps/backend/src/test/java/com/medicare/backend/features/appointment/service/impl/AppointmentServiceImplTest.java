package com.medicare.backend.features.appointment.service.impl;

import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.features.appointment.dto.request.AppointmentCreateRequest;
import com.medicare.backend.features.appointment.dto.request.AppointmentMemberRequest;
import com.medicare.backend.features.appointment.dto.request.AppointmentNotesRequest;
import com.medicare.backend.features.appointment.dto.request.AppointmentUpdateRequest;
import com.medicare.backend.features.appointment.dto.response.AppointmentResponse;
import com.medicare.backend.features.appointment.entity.Appointment;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.appointment.enums.AppointmentStatus;
import com.medicare.backend.features.appointment.mapper.AppointmentMapper;
import com.medicare.backend.features.appointment.repository.AppointmentRepository;
import com.medicare.backend.features.booking.enums.BookingStatus;
import com.medicare.backend.features.booking.entity.BookingRequest;
import com.medicare.backend.features.booking.repository.BookingRequestRepository;
import com.medicare.backend.features.doctorverification.service.DoctorCredentialPolicy;
import org.junit.jupiter.api.BeforeEach;
import com.medicare.backend.features.family.entity.Family;
import com.medicare.backend.features.family.util.FamilySecurityUtil;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import com.medicare.backend.features.healthprofile.repository.HealthProfileRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.lenient;

import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

@ExtendWith(MockitoExtension.class)
class AppointmentServiceImplTest {

    @Mock
    private AppointmentRepository appointmentRepository;
    @Mock
    private HealthProfileRepository healthProfileRepository;
    @Mock
    private AppointmentMapper appointmentMapper;
    @Mock
    private FamilySecurityUtil familySecurityUtil;
    @Mock
    private BookingRequestRepository bookingRequestRepository;
    @Mock
    private DoctorCredentialPolicy doctorCredentialPolicy;

    @InjectMocks
    private AppointmentServiceImpl appointmentService;

    @BeforeEach
    void configureCredentialPolicy() {
        lenient().when(doctorCredentialPolicy.isEligibleDoctor(org.mockito.ArgumentMatchers.any(User.class)))
                .thenReturn(true);
    }

    @Test
    void invalidAppointmentIds_failClosedBeforeRepositoryOrAuthorizationAccess() {
        assertThrows(BadRequestException.class, () -> appointmentService.updateAppointment(0L, new AppointmentUpdateRequest()));
        assertThrows(BadRequestException.class, () -> appointmentService.cancelAppointment(0L));
        assertThrows(BadRequestException.class, () -> appointmentService.completeAppointment(0L));
        assertThrows(BadRequestException.class, () -> appointmentService.assignMember(0L, new AppointmentMemberRequest()));
        assertThrows(BadRequestException.class, () -> appointmentService.getNotes(0L));
        assertThrows(BadRequestException.class, () -> appointmentService.updateNotes(0L, new AppointmentNotesRequest()));

        verifyNoInteractions(
                appointmentRepository,
                healthProfileRepository,
                appointmentMapper,
                familySecurityUtil,
                bookingRequestRepository
        );
    }

    @Test
    void nullAppointmentWritePayloads_failClosedBeforeRepositoryOrAuthorizationAccess() {
        assertThrows(BadRequestException.class, () -> appointmentService.createAppointment(null));
        assertThrows(BadRequestException.class, () -> appointmentService.updateAppointment(11L, null));
        assertThrows(BadRequestException.class, () -> appointmentService.assignMember(11L, null));
        assertThrows(BadRequestException.class, () -> appointmentService.updateNotes(11L, null));

        verifyNoInteractions(
                appointmentRepository,
                healthProfileRepository,
                appointmentMapper,
                familySecurityUtil,
                bookingRequestRepository
        );
    }

    @Test
    void appointmentPayloadContracts_failClosedBeforeSecurityOrPersistence() {
        AppointmentCreateRequest invalidProfile = AppointmentCreateRequest.builder()
                .healthProfileId(0L)
                .appointmentDate(Instant.now().plusSeconds(3600))
                .build();
        AppointmentCreateRequest oversizedCreateNote = AppointmentCreateRequest.builder()
                .healthProfileId(7L)
                .appointmentDate(Instant.now().plusSeconds(3600))
                .notes("x".repeat(2001))
                .build();
        AppointmentUpdateRequest oversizedAddress = AppointmentUpdateRequest.builder()
                .address("x".repeat(501))
                .build();
        AppointmentNotesRequest blankResult = AppointmentNotesRequest.builder()
                .resultNotes("  ")
                .build();
        AppointmentMemberRequest invalidMember = AppointmentMemberRequest.builder()
                .healthProfileId(0L)
                .build();

        assertThrows(BadRequestException.class, () -> appointmentService.createAppointment(invalidProfile));
        assertThrows(BadRequestException.class, () -> appointmentService.createAppointment(oversizedCreateNote));
        assertThrows(BadRequestException.class, () -> appointmentService.updateAppointment(11L, oversizedAddress));
        assertThrows(BadRequestException.class, () -> appointmentService.updateNotes(11L, blankResult));
        assertThrows(BadRequestException.class, () -> appointmentService.assignMember(11L, invalidMember));

        verifyNoInteractions(
                appointmentRepository,
                healthProfileRepository,
                appointmentMapper,
                familySecurityUtil,
                bookingRequestRepository
        );
    }

    @Test
    void getProfileAppointments_doesNotRepeatProfileExistenceQuery() {
        when(appointmentRepository.findByHealthProfileIdOrderByAppointmentDateDescIdDesc(7L))
                .thenReturn(java.util.Collections.emptyList());

        appointmentService.getProfileAppointments(7L);

        verify(familySecurityUtil).checkCanReadHealthProfile(7L);
        verify(healthProfileRepository, never()).existsById(7L);
    }

    @Test
    void getProfileAppointmentsPage_preservesAuthorizationAndPageMetadata() {
        Appointment appointment = Appointment.builder().build();
        when(appointmentRepository.findPageByHealthProfileId(7L, PageRequest.of(1, 2)))
                .thenReturn(new PageImpl<>(java.util.List.of(appointment), PageRequest.of(1, 2), 5));
        when(appointmentMapper.toResponse(appointment)).thenReturn(null);

        com.medicare.backend.core.api.PageResponse<AppointmentResponse> response =
                appointmentService.getProfileAppointmentsPage(7L, PageRequest.of(1, 2));

        assertEquals(1, response.getPage());
        assertEquals(2, response.getSize());
        assertEquals(5, response.getTotalElements());
        assertEquals(3, response.getTotalPages());
        assertFalse(response.isLast());
        verify(familySecurityUtil).checkCanReadHealthProfile(7L);
    }

    @Test
    void getUpcomingAppointments_requestsOnlyScheduledAppointments() {
        when(appointmentRepository.findByHealthProfileIdAndStatusAndAppointmentDateAfterOrderByAppointmentDateAscIdAsc(
                org.mockito.ArgumentMatchers.eq(7L),
                org.mockito.ArgumentMatchers.eq(AppointmentStatus.SCHEDULED),
                org.mockito.ArgumentMatchers.any(Instant.class)))
                .thenReturn(java.util.Collections.emptyList());

        appointmentService.getUpcomingAppointments(7L);

        verify(familySecurityUtil).checkCanReadHealthProfile(7L);
        verify(appointmentRepository).findByHealthProfileIdAndStatusAndAppointmentDateAfterOrderByAppointmentDateAscIdAsc(
                org.mockito.ArgumentMatchers.eq(7L),
                org.mockito.ArgumentMatchers.eq(AppointmentStatus.SCHEDULED),
                org.mockito.ArgumentMatchers.any(Instant.class));
        verify(healthProfileRepository, never()).existsById(7L);
    }

    @Test
    void getUpcomingAppointmentsPage_requestsScheduledFutureAppointmentsOnly() {
        PageRequest pageRequest = PageRequest.of(0, 10);
        when(appointmentRepository.findUpcomingPageByHealthProfileIdAndStatusAndAppointmentDateAfter(
                org.mockito.ArgumentMatchers.eq(7L),
                org.mockito.ArgumentMatchers.eq(AppointmentStatus.SCHEDULED),
                org.mockito.ArgumentMatchers.any(Instant.class),
                org.mockito.ArgumentMatchers.eq(pageRequest)))
                .thenReturn(new PageImpl<>(java.util.Collections.emptyList(), pageRequest, 0));

        com.medicare.backend.core.api.PageResponse<AppointmentResponse> response =
                appointmentService.getUpcomingAppointmentsPage(7L, pageRequest);

        assertTrue(response.isLast());
        verify(familySecurityUtil).checkCanReadHealthProfile(7L);
        verify(healthProfileRepository, never()).existsById(7L);
    }

    @Test
    void createAppointment_rejectsMissingDateBeforeSecurityOrPersistence() {
        AppointmentCreateRequest request = AppointmentCreateRequest.builder()
                .healthProfileId(7L)
                .appointmentDate(null)
                .build();

        assertThrows(BadRequestException.class, () -> appointmentService.createAppointment(request));

        verify(familySecurityUtil).checkCanWriteHealthProfile(7L);
        verifyNoInteractions(healthProfileRepository, appointmentRepository);
    }

    @Test
    void createAppointment_rejectsPastDateBeforeSecurityOrPersistence() {
        AppointmentCreateRequest request = AppointmentCreateRequest.builder()
                .healthProfileId(7L)
                .appointmentDate(Instant.now().minusSeconds(60))
                .build();

        assertThrows(BadRequestException.class, () -> appointmentService.createAppointment(request));

        verify(familySecurityUtil).checkCanWriteHealthProfile(7L);
        verifyNoInteractions(healthProfileRepository, appointmentRepository);
    }

    @Test
    void updateAppointment_rejectsChangedPastDateBeforeBookingMutation() {
        HealthProfile profile = HealthProfile.builder().build();
        profile.setId(7L);
        Appointment appointment = Appointment.builder()
                .healthProfile(profile)
                .appointmentDate(Instant.now().plusSeconds(3600))
                .build();
        appointment.setId(11L);
        AppointmentUpdateRequest request = AppointmentUpdateRequest.builder()
                .appointmentDate(Instant.now().minusSeconds(60))
                .build();

        when(appointmentRepository.findByIdForUpdate(11L)).thenReturn(Optional.of(appointment));

        assertThrows(BadRequestException.class, () -> appointmentService.updateAppointment(11L, request));

        verify(appointmentRepository, never()).save(appointment);
        verifyNoInteractions(bookingRequestRepository);
    }

    @Test
    void linkedAppointment_rejectsPersonalMutationsEvenWithoutSlotConflict() {
        HealthProfile profile = HealthProfile.builder().build();
        profile.setId(7L);
        Appointment appointment = Appointment.builder()
                .healthProfile(profile)
                .appointmentDate(Instant.now().plusSeconds(3600))
                .build();
        appointment.setId(11L);

        User doctor = User.builder()
                .role(com.medicare.backend.features.auth.enums.Role.DOCTOR)
                .build();
        doctor.setId(100L);
        BookingRequest booking = BookingRequest.builder()
                .doctor(doctor)
                .status(BookingStatus.APPROVED)
                .build();
        booking.setId(21L);
        Instant requestedDate = Instant.now().plusSeconds(7200);
        AppointmentUpdateRequest request = AppointmentUpdateRequest.builder()
                .appointmentDate(requestedDate)
                .build();

        when(appointmentRepository.findByIdForUpdate(11L)).thenReturn(Optional.of(appointment));
        when(bookingRequestRepository.findByAppointment(appointment)).thenReturn(Optional.of(booking));
        appointment.setAppointmentDate(Instant.now().minusSeconds(60));
        assertThrows(BadRequestException.class, () -> appointmentService.completeAppointment(11L));
        assertThrows(BadRequestException.class, () -> appointmentService.cancelAppointment(11L));
        AppointmentMemberRequest change = new AppointmentMemberRequest();
        change.setHealthProfileId(8L);
        assertThrows(BadRequestException.class, () -> appointmentService.assignMember(11L, change));
        assertEquals(AppointmentStatus.SCHEDULED, appointment.getStatus());
        assertThrows(BadRequestException.class, () -> appointmentService.updateAppointment(11L, request));

        verify(appointmentRepository, never()).save(appointment);
    }

    @Test
    void updateAppointment_allowsResubmittingExistingPastDate() {
        Instant existingDate = Instant.now().minusSeconds(3600);
        HealthProfile profile = HealthProfile.builder().build();
        profile.setId(7L);
        Appointment appointment = Appointment.builder()
                .healthProfile(profile)
                .appointmentDate(existingDate)
                .build();
        appointment.setId(11L);
        AppointmentUpdateRequest request = AppointmentUpdateRequest.builder()
                .appointmentDate(existingDate)
                .notes("Đã khám")
                .build();

        when(appointmentRepository.findByIdForUpdate(11L)).thenReturn(Optional.of(appointment));
        when(appointmentRepository.save(appointment)).thenReturn(appointment);
        when(bookingRequestRepository.findByAppointment(appointment)).thenReturn(Optional.empty());

        appointmentService.updateAppointment(11L, request);

        verify(appointmentRepository).save(appointment);
        verify(bookingRequestRepository).findByAppointment(appointment);
    }

    @Test
    void updateAppointment_whenCompletedAndCoreFieldChanges_rejectsWithoutMutation() {
        Appointment appointment = appointment(AppointmentStatus.COMPLETED);
        AppointmentUpdateRequest request = AppointmentUpdateRequest.builder()
                .address("Địa chỉ mới")
                .build();
        when(appointmentRepository.findByIdForUpdate(11L)).thenReturn(Optional.of(appointment));

        assertThrows(BadRequestException.class, () -> appointmentService.updateAppointment(11L, request));

        verify(appointmentRepository, never()).save(appointment);
        verifyNoInteractions(bookingRequestRepository);
    }

    @Test
    void updateAppointment_whenCancelledAndPayloadIsIdentical_isIdempotent() {
        Appointment appointment = appointment(AppointmentStatus.CANCELLED);
        appointment.setAddress("Phòng khám A");
        AppointmentUpdateRequest request = AppointmentUpdateRequest.builder()
                .address("Phòng khám A")
                .build();
        when(appointmentRepository.findByIdForUpdate(11L)).thenReturn(Optional.of(appointment));

        appointmentService.updateAppointment(11L, request);

        verify(appointmentRepository, never()).save(appointment);
        verifyNoInteractions(bookingRequestRepository);
    }

    @Test
    void cancelAppointment_whenAlreadyCancelled_isIdempotent() {
        Appointment appointment = appointment(AppointmentStatus.CANCELLED);
        when(appointmentRepository.findByIdForUpdate(11L)).thenReturn(Optional.of(appointment));

        appointmentService.cancelAppointment(11L);

        verify(appointmentRepository, never()).save(appointment);
        verifyNoInteractions(bookingRequestRepository);
    }

    @Test
    void cancelAppointment_whenCompleted_rejectsTerminalTransition() {
        Appointment appointment = appointment(AppointmentStatus.COMPLETED);
        when(appointmentRepository.findByIdForUpdate(11L)).thenReturn(Optional.of(appointment));

        assertThrows(BadRequestException.class, () -> appointmentService.cancelAppointment(11L));

        assertEquals(AppointmentStatus.COMPLETED, appointment.getStatus());
        verify(appointmentRepository, never()).save(appointment);
        verifyNoInteractions(bookingRequestRepository);
    }

    @Test
    void completeAppointment_beforeTheVisitDay_isRejected() {
        Appointment appointment = appointment(AppointmentStatus.SCHEDULED);
        appointment.setAppointmentDate(Instant.now().plus(java.time.Duration.ofDays(2)));
        when(appointmentRepository.findByIdForUpdate(11L)).thenReturn(Optional.of(appointment));

        assertThrows(BadRequestException.class, () -> appointmentService.completeAppointment(11L));

        assertEquals(AppointmentStatus.SCHEDULED, appointment.getStatus());
        verify(appointmentRepository, never()).save(appointment);
    }

    @Test
    void updateNotes_beforeTheVisitDay_doesNotCompleteTheAppointment() {
        Appointment appointment = appointment(AppointmentStatus.SCHEDULED);
        appointment.setAppointmentDate(Instant.now().plus(java.time.Duration.ofDays(2)));
        AppointmentNotesRequest request = AppointmentNotesRequest.builder().resultNotes("Kết quả").build();
        when(appointmentRepository.findByIdForUpdate(11L)).thenReturn(Optional.of(appointment));

        assertThrows(BadRequestException.class, () -> appointmentService.updateNotes(11L, request));

        assertEquals(AppointmentStatus.SCHEDULED, appointment.getStatus());
        assertNull(appointment.getResultNotes());
        verify(appointmentRepository, never()).save(appointment);
    }

    @Test
    void completeAppointment_whenAlreadyCompleted_isIdempotent() {
        Appointment appointment = appointment(AppointmentStatus.COMPLETED);
        when(appointmentRepository.findByIdForUpdate(11L)).thenReturn(Optional.of(appointment));

        appointmentService.completeAppointment(11L);

        verify(appointmentRepository, never()).save(appointment);
        verifyNoInteractions(bookingRequestRepository);
    }

    @Test
    void completeAppointment_whenCancelled_rejectsTerminalTransition() {
        Appointment appointment = appointment(AppointmentStatus.CANCELLED);
        when(appointmentRepository.findByIdForUpdate(11L)).thenReturn(Optional.of(appointment));

        assertThrows(BadRequestException.class, () -> appointmentService.completeAppointment(11L));

        assertEquals(AppointmentStatus.CANCELLED, appointment.getStatus());
        verify(appointmentRepository, never()).save(appointment);
        verifyNoInteractions(bookingRequestRepository);
    }

    @Test
    void updateNotes_whenCancelled_updatesNotesWithoutResurrectingAppointment() {
        Appointment appointment = appointment(AppointmentStatus.CANCELLED);
        AppointmentNotesRequest request = AppointmentNotesRequest.builder().resultNotes("Lý do hủy").build();
        when(appointmentRepository.findByIdForUpdate(11L)).thenReturn(Optional.of(appointment));
        when(appointmentRepository.save(appointment)).thenReturn(appointment);

        appointmentService.updateNotes(11L, request);

        assertEquals(AppointmentStatus.CANCELLED, appointment.getStatus());
        assertEquals("Lý do hủy", appointment.getResultNotes());
        verify(appointmentRepository).save(appointment);
        verify(familySecurityUtil).checkCanWriteHealthProfile(7L);
    }

    @Test
    void updateNotes_whenCompleted_updatesNotesWithoutChangingBooking() {
        Appointment appointment = appointment(AppointmentStatus.COMPLETED);
        AppointmentNotesRequest request = AppointmentNotesRequest.builder().resultNotes("Bổ sung").build();
        when(appointmentRepository.findByIdForUpdate(11L)).thenReturn(Optional.of(appointment));
        when(appointmentRepository.save(appointment)).thenReturn(appointment);

        appointmentService.updateNotes(11L, request);

        assertEquals(AppointmentStatus.COMPLETED, appointment.getStatus());
        verify(appointmentRepository).save(appointment);
        verify(familySecurityUtil).checkCanWriteHealthProfile(7L);
    }

    @Test
    void updateNotes_whenScheduled_completesAppointmentAndLinkedBooking() {
        Appointment appointment = appointment(AppointmentStatus.SCHEDULED);
        User doctor = User.builder().role(com.medicare.backend.features.auth.enums.Role.DOCTOR).build();
        doctor.setId(100L);
        BookingRequest booking = BookingRequest.builder().doctor(doctor).status(BookingStatus.APPROVED).build();
        AppointmentNotesRequest request = AppointmentNotesRequest.builder().resultNotes("Đã khám").build();
        when(appointmentRepository.findByIdForUpdate(11L)).thenReturn(Optional.of(appointment));
        when(appointmentRepository.save(appointment)).thenReturn(appointment);
        when(bookingRequestRepository.findByAppointment(appointment)).thenReturn(Optional.of(booking));
        when(familySecurityUtil.getCurrentUser()).thenReturn(doctor);

        appointmentService.updateNotes(11L, request);

        assertEquals(AppointmentStatus.COMPLETED, appointment.getStatus());
        assertEquals(BookingStatus.COMPLETED, booking.getStatus());
        verify(bookingRequestRepository).save(booking);
    }

    @Test
    void updateNotes_whenLinkedBookingAndCurrentUserIsPatient_rejectsWithAccessDenied() {
        Appointment appointment = appointment(AppointmentStatus.SCHEDULED);
        User doctor = User.builder().role(com.medicare.backend.features.auth.enums.Role.DOCTOR).build();
        doctor.setId(100L);
        User patient = User.builder().role(com.medicare.backend.features.auth.enums.Role.USER).build();
        patient.setId(200L);
        BookingRequest booking = BookingRequest.builder().doctor(doctor).patient(patient).status(BookingStatus.APPROVED).build();
        AppointmentNotesRequest request = AppointmentNotesRequest.builder().resultNotes("Bệnh nhân tự ghi").build();

        when(appointmentRepository.findByIdForUpdate(11L)).thenReturn(Optional.of(appointment));
        when(bookingRequestRepository.findByAppointment(appointment)).thenReturn(Optional.of(booking));
        when(familySecurityUtil.getCurrentUser()).thenReturn(patient);

        assertThrows(org.springframework.security.access.AccessDeniedException.class,
                () -> appointmentService.updateNotes(11L, request));

        assertEquals(AppointmentStatus.SCHEDULED, appointment.getStatus());
        verify(appointmentRepository, never()).save(appointment);
        verify(bookingRequestRepository, never()).save(booking);
    }

    @Test
    void updateNotes_whenLinkedBookingAndCurrentUserIsAssignedDoctor_allowsAndUpdateNotes() {
        Appointment appointment = appointment(AppointmentStatus.SCHEDULED);
        User doctor = User.builder().role(com.medicare.backend.features.auth.enums.Role.DOCTOR).build();
        doctor.setId(100L);
        BookingRequest booking = BookingRequest.builder().doctor(doctor).status(BookingStatus.APPROVED).build();
        AppointmentNotesRequest request = AppointmentNotesRequest.builder().resultNotes("Bác sĩ ghi chú").build();

        when(appointmentRepository.findByIdForUpdate(11L)).thenReturn(Optional.of(appointment));
        when(bookingRequestRepository.findByAppointment(appointment)).thenReturn(Optional.of(booking));
        when(familySecurityUtil.getCurrentUser()).thenReturn(doctor);
        when(appointmentRepository.save(appointment)).thenReturn(appointment);

        appointmentService.updateNotes(11L, request);

        assertEquals(AppointmentStatus.COMPLETED, appointment.getStatus());
        assertEquals("Bác sĩ ghi chú", appointment.getResultNotes());
        assertEquals(BookingStatus.COMPLETED, booking.getStatus());
        assertEquals("Bác sĩ ghi chú", booking.getConfirmedNote());
        verify(appointmentRepository).save(appointment);
        verify(bookingRequestRepository).save(booking);
    }

    @Test
    void updateNotes_whenLinkedBookingAndCurrentUserIsAdmin_allowsAndUpdateNotes() {
        Appointment appointment = appointment(AppointmentStatus.SCHEDULED);
        User doctor = User.builder().role(com.medicare.backend.features.auth.enums.Role.DOCTOR).build();
        doctor.setId(100L);
        User admin = User.builder().role(com.medicare.backend.features.auth.enums.Role.ADMIN).build();
        admin.setId(999L);
        BookingRequest booking = BookingRequest.builder().doctor(doctor).status(BookingStatus.APPROVED).build();
        AppointmentNotesRequest request = AppointmentNotesRequest.builder().resultNotes("Admin ghi chú").build();

        when(appointmentRepository.findByIdForUpdate(11L)).thenReturn(Optional.of(appointment));
        when(bookingRequestRepository.findByAppointment(appointment)).thenReturn(Optional.of(booking));
        when(familySecurityUtil.getCurrentUser()).thenReturn(admin);
        when(appointmentRepository.save(appointment)).thenReturn(appointment);

        appointmentService.updateNotes(11L, request);

        assertEquals(AppointmentStatus.COMPLETED, appointment.getStatus());
        assertEquals("Admin ghi chú", appointment.getResultNotes());
        assertEquals(BookingStatus.COMPLETED, booking.getStatus());
        verify(appointmentRepository).save(appointment);
        verify(bookingRequestRepository).save(booking);
    }

    @Test
    void getNotes_whenLinkedBookingAndCurrentUserIsAuthorizedReader_returnsNotes() {
        Appointment appointment = appointment(AppointmentStatus.COMPLETED);
        appointment.setResultNotes("Ghi chú kết quả");
        User doctor = User.builder().role(com.medicare.backend.features.auth.enums.Role.DOCTOR).build();
        doctor.setId(100L);
        User patient = User.builder().role(com.medicare.backend.features.auth.enums.Role.USER).build();
        patient.setId(200L);
        BookingRequest booking = BookingRequest.builder().doctor(doctor).patient(patient).build();

        when(appointmentRepository.findById(11L)).thenReturn(Optional.of(appointment));
        when(bookingRequestRepository.findByAppointment(appointment)).thenReturn(Optional.of(booking));
        when(familySecurityUtil.getCurrentUser()).thenReturn(patient);

        String notes = appointmentService.getNotes(11L);

        assertEquals("Ghi chú kết quả", notes);
        verify(familySecurityUtil).checkCanReadHealthProfile(7L);
    }

    @Test
    void getNotes_whenLinkedBookingAndCurrentUserIsAssignedDoctor_returnsNotesWithoutProfileCheck() {
        Appointment appointment = appointment(AppointmentStatus.COMPLETED);
        appointment.setResultNotes("Ghi chú bác sĩ");
        User doctor = User.builder().role(com.medicare.backend.features.auth.enums.Role.DOCTOR).build();
        doctor.setId(100L);
        BookingRequest booking = BookingRequest.builder().doctor(doctor).build();

        when(appointmentRepository.findById(11L)).thenReturn(Optional.of(appointment));
        when(bookingRequestRepository.findByAppointment(appointment)).thenReturn(Optional.of(booking));
        when(familySecurityUtil.getCurrentUser()).thenReturn(doctor);

        String notes = appointmentService.getNotes(11L);

        assertEquals("Ghi chú bác sĩ", notes);
        verify(familySecurityUtil, never()).checkCanReadHealthProfile(7L);
    }

    @Test
    void getNotes_whenLinkedBookingAndUserUnauthorized_throwsAccessDenied() {
        Appointment appointment = appointment(AppointmentStatus.COMPLETED);
        User doctor = User.builder().role(com.medicare.backend.features.auth.enums.Role.DOCTOR).build();
        doctor.setId(100L);
        User stranger = User.builder().role(com.medicare.backend.features.auth.enums.Role.USER).build();
        stranger.setId(300L);
        BookingRequest booking = BookingRequest.builder().doctor(doctor).build();

        when(appointmentRepository.findById(11L)).thenReturn(Optional.of(appointment));
        when(bookingRequestRepository.findByAppointment(appointment)).thenReturn(Optional.of(booking));
        when(familySecurityUtil.getCurrentUser()).thenReturn(stranger);
        when(familySecurityUtil.checkCanReadHealthProfile(7L))
                .thenThrow(new org.springframework.security.access.AccessDeniedException("No access"));

        assertThrows(org.springframework.security.access.AccessDeniedException.class,
                () -> appointmentService.getNotes(11L));
    }

    @Test
    void getNotes_whenStandaloneAppointment_usesStandaloneAccessCheck() {
        Appointment appointment = appointment(AppointmentStatus.COMPLETED);
        appointment.setResultNotes("Ghi chú cá nhân");

        when(appointmentRepository.findById(11L)).thenReturn(Optional.of(appointment));
        when(bookingRequestRepository.findByAppointment(appointment)).thenReturn(Optional.empty());

        String notes = appointmentService.getNotes(11L);

        assertEquals("Ghi chú cá nhân", notes);
        verify(familySecurityUtil).checkCanWriteHealthProfile(7L);
    }

    @Test
    void assignMember_whenTransferringBetweenIndependentPersonalProfiles_rejectsBeforeSave() {
        User sourceUser = User.builder().build();
        sourceUser.setId(1L);
        User targetUser = User.builder().build();
        targetUser.setId(2L);

        HealthProfile sourceProfile = HealthProfile.builder().user(sourceUser).build();
        sourceProfile.setId(7L);
        HealthProfile targetProfile = HealthProfile.builder().user(targetUser).build();
        targetProfile.setId(8L);

        Appointment appointment = Appointment.builder()
                .healthProfile(sourceProfile)
                .appointmentDate(Instant.now().plusSeconds(3600))
                .status(AppointmentStatus.SCHEDULED)
                .build();
        appointment.setId(11L);

        AppointmentMemberRequest request = AppointmentMemberRequest.builder()
                .healthProfileId(8L)
                .build();

        when(appointmentRepository.findByIdForUpdate(11L)).thenReturn(Optional.of(appointment));
        when(healthProfileRepository.findByIdAndDeletedAtIsNull(8L)).thenReturn(Optional.of(targetProfile));

        assertThrows(BadRequestException.class, () -> appointmentService.assignMember(11L, request));

        verify(appointmentRepository, never()).save(appointment);
    }

    @Test
    void assignMember_whenAppointmentIsTerminal_rejectsBeforeProfileLookup() {
        Appointment appointment = appointment(AppointmentStatus.COMPLETED);
        AppointmentMemberRequest request = AppointmentMemberRequest.builder()
                .healthProfileId(8L)
                .build();
        when(appointmentRepository.findByIdForUpdate(11L)).thenReturn(Optional.of(appointment));

        assertThrows(BadRequestException.class,
                () -> appointmentService.assignMember(11L, request));

        verifyNoInteractions(healthProfileRepository);
        verify(familySecurityUtil).checkCanWriteHealthProfile(7L);
        verify(appointmentRepository, never()).save(appointment);
    }

    @Test
    void assignMember_whenReassigningWithinSamePersonalOwner_allowsBeforeSave() {
        User user = User.builder().build();
        user.setId(1L);

        HealthProfile sourceProfile = HealthProfile.builder().user(user).build();
        sourceProfile.setId(7L);
        HealthProfile targetProfile = HealthProfile.builder().user(user).build();
        targetProfile.setId(8L);

        Appointment appointment = Appointment.builder()
                .healthProfile(sourceProfile)
                .appointmentDate(Instant.now().plusSeconds(3600))
                .status(AppointmentStatus.SCHEDULED)
                .build();
        appointment.setId(11L);

        AppointmentMemberRequest request = AppointmentMemberRequest.builder()
                .healthProfileId(8L)
                .build();

        when(appointmentRepository.findByIdForUpdate(11L)).thenReturn(Optional.of(appointment));
        when(healthProfileRepository.findByIdAndDeletedAtIsNull(8L)).thenReturn(Optional.of(targetProfile));
        when(appointmentRepository.save(appointment)).thenReturn(appointment);

        appointmentService.assignMember(11L, request);

        assertEquals(targetProfile, appointment.getHealthProfile());
        verify(appointmentRepository).save(appointment);
    }

    @Test
    void assignMember_whenTransferringBetweenFamilyAndPersonalProfile_rejectsBeforeSave() {
        Family family = Family.builder().build();
        family.setId(10L);

        HealthProfile sourceProfile = HealthProfile.builder().build();
        sourceProfile.setId(7L);
        sourceProfile.setFamily(family);

        Appointment appointment = Appointment.builder()
                .healthProfile(sourceProfile)
                .appointmentDate(Instant.now().plusSeconds(3600))
                .status(AppointmentStatus.SCHEDULED)
                .build();
        appointment.setId(11L);

        HealthProfile targetPersonalProfile = HealthProfile.builder().build();
        targetPersonalProfile.setId(8L);
        targetPersonalProfile.setFamily(null);

        AppointmentMemberRequest request = AppointmentMemberRequest.builder()
                .healthProfileId(8L)
                .build();

        when(appointmentRepository.findByIdForUpdate(11L)).thenReturn(Optional.of(appointment));
        when(healthProfileRepository.findByIdAndDeletedAtIsNull(8L)).thenReturn(Optional.of(targetPersonalProfile));

        assertThrows(BadRequestException.class, () -> appointmentService.assignMember(11L, request));

        verify(appointmentRepository, never()).save(appointment);
    }

    @Test
    void newAppointment_defaultsVersionToZeroForOptimisticLocking() {
        assertEquals(0L, appointment(AppointmentStatus.SCHEDULED).getVersion());
    }

    @Test
    void updateAppointment_whenDateChanged_resetsReminderSentToFalse() {
        Instant oldDate = Instant.now().plusSeconds(3600);
        Instant newDate = oldDate.plusSeconds(7200);
        HealthProfile profile = HealthProfile.builder().build();
        profile.setId(7L);
        Appointment appointment = Appointment.builder()
                .healthProfile(profile)
                .appointmentDate(oldDate)
                .reminderSent(true)
                .build();
        appointment.setId(11L);
        AppointmentUpdateRequest request = AppointmentUpdateRequest.builder()
                .appointmentDate(newDate)
                .build();

        when(appointmentRepository.findByIdForUpdate(11L)).thenReturn(Optional.of(appointment));
        when(appointmentRepository.save(appointment)).thenReturn(appointment);
        when(bookingRequestRepository.findByAppointment(appointment)).thenReturn(Optional.empty());

        appointmentService.updateAppointment(11L, request);

        assertEquals(newDate, appointment.getAppointmentDate());
        assertFalse(appointment.getReminderSent());
        verify(appointmentRepository).save(appointment);
    }

    @Test
    void updateAppointment_whenDateUnchangedOrOmitted_preservesReminderSentState() {
        Instant currentDate = Instant.now().plusSeconds(3600);
        HealthProfile profile = HealthProfile.builder().build();
        profile.setId(7L);
        Appointment appointment = Appointment.builder()
                .healthProfile(profile)
                .appointmentDate(currentDate)
                .reminderSent(true)
                .build();
        appointment.setId(11L);

        // Case 1: Same date resubmitted
        AppointmentUpdateRequest sameDateRequest = AppointmentUpdateRequest.builder()
                .appointmentDate(currentDate)
                .notes("Cập nhật ghi chú")
                .build();

        when(appointmentRepository.findByIdForUpdate(11L)).thenReturn(Optional.of(appointment));
        when(appointmentRepository.save(appointment)).thenReturn(appointment);
        when(bookingRequestRepository.findByAppointment(appointment)).thenReturn(Optional.empty());

        appointmentService.updateAppointment(11L, sameDateRequest);

        assertTrue(appointment.getReminderSent());

        // Case 2: Date omitted (null)
        AppointmentUpdateRequest omittedDateRequest = AppointmentUpdateRequest.builder()
                .address("Địa chỉ mới")
                .build();

        appointmentService.updateAppointment(11L, omittedDateRequest);

        assertTrue(appointment.getReminderSent());
    }

    private Appointment appointment(AppointmentStatus status) {
        HealthProfile profile = HealthProfile.builder().build();
        profile.setId(7L);
        Appointment appointment = Appointment.builder()
                .healthProfile(profile)
                .appointmentDate(Instant.now())
                .status(status)
                .build();
        appointment.setId(11L);
        return appointment;
    }
}
