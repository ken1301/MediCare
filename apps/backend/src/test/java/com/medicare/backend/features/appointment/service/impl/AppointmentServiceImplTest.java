package com.medicare.backend.features.appointment.service.impl;

import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.features.appointment.dto.request.AppointmentCreateRequest;
import com.medicare.backend.features.appointment.dto.request.AppointmentMemberRequest;
import com.medicare.backend.features.appointment.dto.request.AppointmentNotesRequest;
import com.medicare.backend.features.appointment.dto.request.AppointmentUpdateRequest;
import com.medicare.backend.features.appointment.entity.Appointment;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.appointment.enums.AppointmentStatus;
import com.medicare.backend.features.appointment.mapper.AppointmentMapper;
import com.medicare.backend.features.appointment.repository.AppointmentRepository;
import com.medicare.backend.features.booking.enums.BookingStatus;
import com.medicare.backend.features.booking.entity.BookingRequest;
import com.medicare.backend.features.booking.repository.BookingRequestRepository;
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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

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

    @InjectMocks
    private AppointmentServiceImpl appointmentService;

    @Test
    void getProfileAppointments_doesNotRepeatProfileExistenceQuery() {
        when(appointmentRepository.findByHealthProfileIdOrderByAppointmentDateDesc(7L))
                .thenReturn(java.util.Collections.emptyList());

        appointmentService.getProfileAppointments(7L);

        verify(familySecurityUtil).checkCanReadHealthProfile(7L);
        verify(healthProfileRepository, never()).existsById(7L);
    }

    @Test
    void getUpcomingAppointments_requestsOnlyScheduledAppointments() {
        when(appointmentRepository.findByHealthProfileIdAndStatusAndAppointmentDateAfterOrderByAppointmentDateAsc(
                org.mockito.ArgumentMatchers.eq(7L),
                org.mockito.ArgumentMatchers.eq(AppointmentStatus.SCHEDULED),
                org.mockito.ArgumentMatchers.any(Instant.class)))
                .thenReturn(java.util.Collections.emptyList());

        appointmentService.getUpcomingAppointments(7L);

        verify(familySecurityUtil).checkCanReadHealthProfile(7L);
        verify(appointmentRepository).findByHealthProfileIdAndStatusAndAppointmentDateAfterOrderByAppointmentDateAsc(
                org.mockito.ArgumentMatchers.eq(7L),
                org.mockito.ArgumentMatchers.eq(AppointmentStatus.SCHEDULED),
                org.mockito.ArgumentMatchers.any(Instant.class));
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

        when(appointmentRepository.findById(11L)).thenReturn(Optional.of(appointment));

        assertThrows(BadRequestException.class, () -> appointmentService.updateAppointment(11L, request));

        verify(appointmentRepository, never()).save(appointment);
        verifyNoInteractions(bookingRequestRepository);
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

        when(appointmentRepository.findById(11L)).thenReturn(Optional.of(appointment));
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
        when(appointmentRepository.findById(11L)).thenReturn(Optional.of(appointment));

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
        when(appointmentRepository.findById(11L)).thenReturn(Optional.of(appointment));

        appointmentService.updateAppointment(11L, request);

        verify(appointmentRepository, never()).save(appointment);
        verifyNoInteractions(bookingRequestRepository);
    }

    @Test
    void cancelAppointment_whenAlreadyCancelled_isIdempotent() {
        Appointment appointment = appointment(AppointmentStatus.CANCELLED);
        when(appointmentRepository.findById(11L)).thenReturn(Optional.of(appointment));

        appointmentService.cancelAppointment(11L);

        verify(appointmentRepository, never()).save(appointment);
        verifyNoInteractions(bookingRequestRepository);
    }

    @Test
    void cancelAppointment_whenCompleted_rejectsTerminalTransition() {
        Appointment appointment = appointment(AppointmentStatus.COMPLETED);
        when(appointmentRepository.findById(11L)).thenReturn(Optional.of(appointment));

        assertThrows(BadRequestException.class, () -> appointmentService.cancelAppointment(11L));

        assertEquals(AppointmentStatus.COMPLETED, appointment.getStatus());
        verify(appointmentRepository, never()).save(appointment);
        verifyNoInteractions(bookingRequestRepository);
    }

    @Test
    void completeAppointment_whenAlreadyCompleted_isIdempotent() {
        Appointment appointment = appointment(AppointmentStatus.COMPLETED);
        when(appointmentRepository.findById(11L)).thenReturn(Optional.of(appointment));

        appointmentService.completeAppointment(11L);

        verify(appointmentRepository, never()).save(appointment);
        verifyNoInteractions(bookingRequestRepository);
    }

    @Test
    void completeAppointment_whenCancelled_rejectsTerminalTransition() {
        Appointment appointment = appointment(AppointmentStatus.CANCELLED);
        when(appointmentRepository.findById(11L)).thenReturn(Optional.of(appointment));

        assertThrows(BadRequestException.class, () -> appointmentService.completeAppointment(11L));

        assertEquals(AppointmentStatus.CANCELLED, appointment.getStatus());
        verify(appointmentRepository, never()).save(appointment);
        verifyNoInteractions(bookingRequestRepository);
    }

    @Test
    void updateNotes_whenCancelled_updatesNotesWithoutResurrectingAppointment() {
        Appointment appointment = appointment(AppointmentStatus.CANCELLED);
        AppointmentNotesRequest request = AppointmentNotesRequest.builder().resultNotes("Lý do hủy").build();
        when(appointmentRepository.findById(11L)).thenReturn(Optional.of(appointment));
        when(appointmentRepository.save(appointment)).thenReturn(appointment);

        appointmentService.updateNotes(11L, request);

        assertEquals(AppointmentStatus.CANCELLED, appointment.getStatus());
        assertEquals("Lý do hủy", appointment.getResultNotes());
        verify(appointmentRepository).save(appointment);
        verifyNoInteractions(bookingRequestRepository);
    }

    @Test
    void updateNotes_whenCompleted_updatesNotesWithoutChangingBooking() {
        Appointment appointment = appointment(AppointmentStatus.COMPLETED);
        AppointmentNotesRequest request = AppointmentNotesRequest.builder().resultNotes("Bổ sung").build();
        when(appointmentRepository.findById(11L)).thenReturn(Optional.of(appointment));
        when(appointmentRepository.save(appointment)).thenReturn(appointment);

        appointmentService.updateNotes(11L, request);

        assertEquals(AppointmentStatus.COMPLETED, appointment.getStatus());
        verify(appointmentRepository).save(appointment);
        verifyNoInteractions(bookingRequestRepository);
    }

    @Test
    void updateNotes_whenScheduled_completesAppointmentAndLinkedBooking() {
        Appointment appointment = appointment(AppointmentStatus.SCHEDULED);
        BookingRequest booking = BookingRequest.builder().status(BookingStatus.APPROVED).build();
        AppointmentNotesRequest request = AppointmentNotesRequest.builder().resultNotes("Đã khám").build();
        when(appointmentRepository.findById(11L)).thenReturn(Optional.of(appointment));
        when(appointmentRepository.save(appointment)).thenReturn(appointment);
        when(bookingRequestRepository.findByAppointment(appointment)).thenReturn(Optional.of(booking));

        appointmentService.updateNotes(11L, request);

        assertEquals(AppointmentStatus.COMPLETED, appointment.getStatus());
        assertEquals(BookingStatus.COMPLETED, booking.getStatus());
        verify(bookingRequestRepository).save(booking);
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

        when(appointmentRepository.findById(11L)).thenReturn(Optional.of(appointment));
        when(healthProfileRepository.findByIdAndDeletedAtIsNull(8L)).thenReturn(Optional.of(targetProfile));

        assertThrows(BadRequestException.class, () -> appointmentService.assignMember(11L, request));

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

        when(appointmentRepository.findById(11L)).thenReturn(Optional.of(appointment));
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

        when(appointmentRepository.findById(11L)).thenReturn(Optional.of(appointment));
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

        when(appointmentRepository.findById(11L)).thenReturn(Optional.of(appointment));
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

        when(appointmentRepository.findById(11L)).thenReturn(Optional.of(appointment));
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
                .appointmentDate(Instant.now().plusSeconds(3600))
                .status(status)
                .build();
        appointment.setId(11L);
        return appointment;
    }
}
