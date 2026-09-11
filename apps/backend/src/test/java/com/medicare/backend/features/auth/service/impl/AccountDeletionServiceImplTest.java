package com.medicare.backend.features.auth.service.impl;

import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.features.auth.dto.request.DeleteAccountRequest;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.AuthProvider;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.auth.repository.UserRepository;
import com.medicare.backend.features.auth.service.RefreshTokenSessionService;
import com.medicare.backend.features.appointment.entity.Appointment;
import com.medicare.backend.features.appointment.enums.AppointmentStatus;
import com.medicare.backend.features.appointment.repository.AppointmentRepository;
import com.medicare.backend.features.booking.entity.BookingRequest;
import com.medicare.backend.features.booking.enums.BookingStatus;
import com.medicare.backend.features.booking.repository.BookingRequestRepository;
import com.medicare.backend.features.community.repository.UserGroupMembershipRepository;
import com.medicare.backend.features.family.entity.Family;
import com.medicare.backend.features.family.repository.FamilyMemberRepository;
import com.medicare.backend.features.family.repository.FamilyRepository;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import com.medicare.backend.features.healthprofile.repository.HealthProfileRepository;
import com.medicare.backend.features.healthprofile.repository.ProfilePrivacyGrantRepository;
import com.medicare.backend.features.medication.entity.Medication;
import com.medicare.backend.features.medication.enums.MedicationStatus;
import com.medicare.backend.features.medication.repository.MedicationRepository;
import com.medicare.backend.features.doctorverification.entity.DoctorVerification;
import com.medicare.backend.features.doctorverification.repository.DoctorVerificationRepository;
import com.medicare.backend.features.media.entity.MediaFile;
import com.medicare.backend.features.media.enums.MediaFileStatus;
import com.medicare.backend.features.media.repository.MediaFileRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.access.AccessDeniedException;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AccountDeletionServiceImplTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private FamilyRepository familyRepository;
    @Mock
    private FamilyMemberRepository familyMemberRepository;
    @Mock
    private UserGroupMembershipRepository userGroupMembershipRepository;
    @Mock
    private HealthProfileRepository healthProfileRepository;
    @Mock
    private ProfilePrivacyGrantRepository profilePrivacyGrantRepository;
    @Mock
    private AppointmentRepository appointmentRepository;
    @Mock
    private BookingRequestRepository bookingRequestRepository;
    @Mock
    private MedicationRepository medicationRepository;
    @Mock
    private DoctorVerificationRepository doctorVerificationRepository;
    @Mock
    private MediaFileRepository mediaFileRepository;
    @Mock
    private RefreshTokenSessionService refreshTokenSessionService;

    @InjectMocks
    private AccountDeletionServiceImpl service;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void deleteCurrentUser_rejectsMissingAuthenticationBeforeUserLookup() {
        assertThrows(com.medicare.backend.core.exception.UnauthorizedException.class,
                () -> service.deleteCurrentUser(request("current-password")));

        verify(userRepository, never()).findByEmailForUpdate(any());
    }

    @Test
    void deleteCurrentUser_rejectsUnauthenticatedPrincipalBeforeUserLookup() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("person@example.com", "token"));

        assertThrows(com.medicare.backend.core.exception.UnauthorizedException.class,
                () -> service.deleteCurrentUser(request("current-password")));

        verify(userRepository, never()).findByEmailForUpdate(any());
    }

    @Test
    void deleteCurrentUser_rejectsAnonymousPrincipalBeforeUserLookup() {
        SecurityContextHolder.getContext().setAuthentication(
                new AnonymousAuthenticationToken(
                        "key", "anonymousUser", List.of(new SimpleGrantedAuthority("ROLE_ANONYMOUS"))));

        assertThrows(com.medicare.backend.core.exception.UnauthorizedException.class,
                () -> service.deleteCurrentUser(request("current-password")));

        verify(userRepository, never()).findByEmailForUpdate(any());
    }

    @Test
    void deleteCurrentUser_revokesAccessAnonymizesUserAndPreservesSharedFamilyProfile() {
        User user = user(42L, "person@example.com");
        user.setPasswordHash("encoded-password");
        user.setAuthProvider(AuthProvider.LOCAL);
        HealthProfile personal = HealthProfile.builder().user(user).isChild(false).build();
        personal.setId(11L);
        HealthProfile shared = HealthProfile.builder().user(user).family(new Family()).isChild(false).build();
        shared.setId(12L);
        DeleteAccountRequest request = request("current-password");

        authenticateAs(user.getEmail());
        when(userRepository.findByEmailForUpdate(user.getEmail())).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("current-password", "encoded-password")).thenReturn(true);
        when(passwordEncoder.encode(anyString())).thenReturn("deleted-password-hash");
        when(healthProfileRepository.findAllByUserId(42L)).thenReturn(List.of(personal, shared));

        service.deleteCurrentUser(request);

        assertFalse(user.getIsActive());
        assertEquals(Role.USER, user.getRole());
        assertEquals("deleted+42@invalid.medicare.local", user.getEmail());
        assertEquals("Deleted user", user.getFullName());
        assertNotNull(user.getPasswordHash());
        assertEquals("deleted-password-hash", user.getPasswordHash());
        assertNull(personal.getUser());
        assertEquals("Deleted profile", personal.getFullName());
        assertNull(shared.getUser());
        verify(profilePrivacyGrantRepository).revokeActiveGrantsForProfile(11L, personal.getDeletedAt());
        verify(familyMemberRepository).deleteAllByUserId(42L);
        verify(userGroupMembershipRepository).deleteAllByUserId(42L);
        verify(refreshTokenSessionService).revokeAll(user);
        verify(healthProfileRepository).saveAll(any());
        verify(userRepository).save(user);
    }

    @Test
    void deleteCurrentUser_queuesOwnedVerificationDocumentsForPurge() {
        User user = user(42L, "doctor@example.com");
        user.setPasswordHash("encoded-password");
        user.setAuthProvider(AuthProvider.LOCAL);
        DoctorVerification verification = DoctorVerification.builder()
                .user(user)
                .certificationNumber("CERT-42")
                .specialty("Pediatrics")
                .hospitalName("Hospital")
                .documentUrl("http://localhost:8080/media/files/doctor-verifications/42/2026/09/document.png")
                .build();
        MediaFile mediaFile = MediaFile.builder()
                .owner(user)
                .category("doctor-verifications")
                .relativePath("doctor-verifications/42/2026/09/document.png")
                .contentType("image/png")
                .sizeBytes(10L)
                .status(MediaFileStatus.COMMITTED)
                .build();

        authenticateAs(user.getEmail());
        when(userRepository.findByEmailForUpdate(user.getEmail())).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("current-password", "encoded-password")).thenReturn(true);
        when(healthProfileRepository.findAllByUserId(42L)).thenReturn(List.of());
        when(doctorVerificationRepository.findAllByUserIdIn(List.of(42L))).thenReturn(List.of(verification));
        when(mediaFileRepository.findAllByOwnerId(42L)).thenReturn(List.of(mediaFile));

        service.deleteCurrentUser(request("current-password"));

        assertNull(verification.getDocumentUrl());
        assertEquals(MediaFileStatus.PENDING_DELETE, mediaFile.getStatus());
        assertEquals("ACCOUNT_DELETED", mediaFile.getPurgeReason());
        assertFalse(user.getIsActive());
        verify(doctorVerificationRepository).saveAll(List.of(verification));
        verify(mediaFileRepository).saveAll(List.of(mediaFile));
    }

    @Test
    void deleteCurrentUser_rejectsFamilyOwnerBeforeMutatingAnything() {
        User user = user(42L, "owner@example.com");
        DeleteAccountRequest request = request("current-password");

        authenticateAs(user.getEmail());
        when(userRepository.findByEmailForUpdate(user.getEmail())).thenReturn(Optional.of(user));
        when(familyRepository.existsByOwnerId(42L)).thenReturn(true);

        assertThrows(BadRequestException.class, () -> service.deleteCurrentUser(request));

        verify(familyMemberRepository, never()).deleteAllByUserId(42L);
        verify(userGroupMembershipRepository, never()).deleteAllByUserId(42L);
        verify(refreshTokenSessionService, never()).revokeAll(any());
        verify(userRepository, never()).save(any());
    }

    @Test
    void deleteCurrentUser_cancelsOnlyPersonalOperationalDependencies() {
        User user = user(42L, "person@example.com");
        user.setPasswordHash("encoded-password");
        user.setAuthProvider(AuthProvider.LOCAL);
        HealthProfile personal = HealthProfile.builder().user(user).isChild(false).build();
        personal.setId(11L);
        Appointment scheduledAppointment = Appointment.builder().healthProfile(personal).status(AppointmentStatus.SCHEDULED).build();
        Appointment completedAppointment = Appointment.builder().healthProfile(personal).status(AppointmentStatus.COMPLETED).build();
        BookingRequest pendingBooking = BookingRequest.builder().healthProfile(personal).status(BookingStatus.PENDING).build();
        BookingRequest completedBooking = BookingRequest.builder().healthProfile(personal).status(BookingStatus.COMPLETED).build();
        Medication activeMedication = Medication.builder().healthProfile(personal).status(MedicationStatus.ACTIVE).build();
        Medication completedMedication = Medication.builder().healthProfile(personal).status(MedicationStatus.COMPLETED).build();

        authenticateAs(user.getEmail());
        when(userRepository.findByEmailForUpdate(user.getEmail())).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("current-password", "encoded-password")).thenReturn(true);
        when(healthProfileRepository.findAllByUserId(42L)).thenReturn(List.of(personal));
        when(appointmentRepository.findAllByHealthProfileId(11L)).thenReturn(List.of(scheduledAppointment, completedAppointment));
        when(bookingRequestRepository.findAllByHealthProfileId(11L)).thenReturn(List.of(pendingBooking, completedBooking));
        when(medicationRepository.findAllByHealthProfileId(11L)).thenReturn(List.of(activeMedication, completedMedication));

        service.deleteCurrentUser(request("current-password"));

        assertEquals(AppointmentStatus.CANCELLED, scheduledAppointment.getStatus());
        assertEquals(AppointmentStatus.COMPLETED, completedAppointment.getStatus());
        assertEquals(BookingStatus.CANCELLED, pendingBooking.getStatus());
        assertEquals(BookingStatus.COMPLETED, completedBooking.getStatus());
        assertEquals(MedicationStatus.CANCELLED, activeMedication.getStatus());
        assertEquals(MedicationStatus.COMPLETED, completedMedication.getStatus());
        verify(appointmentRepository).saveAll(List.of(scheduledAppointment));
        verify(bookingRequestRepository).saveAll(List.of(pendingBooking));
        verify(medicationRepository).saveAll(List.of(activeMedication));
    }

    @Test
    void deleteCurrentUser_requiresCurrentPasswordForLocalAccount() {
        User user = user(42L, "person@example.com");
        user.setPasswordHash("encoded-password");
        user.setAuthProvider(AuthProvider.LOCAL);

        authenticateAs(user.getEmail());
        when(userRepository.findByEmailForUpdate(user.getEmail())).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrong-password", "encoded-password")).thenReturn(false);

        assertThrows(BadRequestException.class, () -> service.deleteCurrentUser(request("wrong-password")));

        verify(healthProfileRepository, never()).findAllByUserId(42L);
        verify(userRepository, never()).save(any());
    }

    private static DeleteAccountRequest request(String password) {
        DeleteAccountRequest request = new DeleteAccountRequest();
        request.setConfirmation("DELETE");
        request.setPassword(password);
        return request;
    }

    private static User user(Long id, String email) {
        User user = User.builder()
                .email(email)
                .fullName("Person")
                .role(Role.USER)
                .isActive(true)
                .build();
        user.setId(id);
        return user;
    }

    private static void authenticateAs(String email) {
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(email, null, List.of()));
    }
}
