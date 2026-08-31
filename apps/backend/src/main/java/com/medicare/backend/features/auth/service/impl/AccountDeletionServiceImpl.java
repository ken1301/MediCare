package com.medicare.backend.features.auth.service.impl;

import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.core.exception.ResourceNotFoundException;
import com.medicare.backend.features.auth.dto.request.DeleteAccountRequest;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.AuthProvider;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.auth.repository.UserRepository;
import com.medicare.backend.features.auth.service.AccountDeletionService;
import com.medicare.backend.features.auth.service.RefreshTokenSessionService;
import com.medicare.backend.features.appointment.entity.Appointment;
import com.medicare.backend.features.appointment.enums.AppointmentStatus;
import com.medicare.backend.features.appointment.repository.AppointmentRepository;
import com.medicare.backend.features.booking.entity.BookingRequest;
import com.medicare.backend.features.booking.enums.BookingStatus;
import com.medicare.backend.features.booking.repository.BookingRequestRepository;
import com.medicare.backend.features.community.repository.UserGroupMembershipRepository;
import com.medicare.backend.features.family.repository.FamilyMemberRepository;
import com.medicare.backend.features.family.repository.FamilyRepository;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import com.medicare.backend.features.healthprofile.repository.HealthProfileRepository;
import com.medicare.backend.features.healthprofile.repository.ProfilePrivacyGrantRepository;
import com.medicare.backend.features.medication.entity.Medication;
import com.medicare.backend.features.medication.enums.MedicationStatus;
import com.medicare.backend.features.medication.repository.MedicationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class AccountDeletionServiceImpl implements AccountDeletionService {

    private static final String CONFIRMATION = "DELETE";
    private static final String ANONYMOUS_NAME = "Deleted user";

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final FamilyRepository familyRepository;
    private final FamilyMemberRepository familyMemberRepository;
    private final UserGroupMembershipRepository userGroupMembershipRepository;
    private final HealthProfileRepository healthProfileRepository;
    private final ProfilePrivacyGrantRepository profilePrivacyGrantRepository;
    private final AppointmentRepository appointmentRepository;
    private final BookingRequestRepository bookingRequestRepository;
    private final MedicationRepository medicationRepository;
    private final RefreshTokenSessionService refreshTokenSessionService;

    @Override
    @Transactional
    public void deleteCurrentUser(DeleteAccountRequest request) {
        if (request == null || !CONFIRMATION.equals(request.getConfirmation())) {
            throw new BadRequestException("Type DELETE to confirm account deletion");
        }

        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User", "email", email));
        if (!Boolean.TRUE.equals(user.getIsActive())) {
            throw new BadRequestException("Account is already inactive");
        }
        if (familyRepository.existsByOwnerId(user.getId())) {
            throw new BadRequestException("Transfer family ownership before deleting this account");
        }
        if ((user.getAuthProvider() == null || user.getAuthProvider() == AuthProvider.LOCAL)
                && (request.getPassword() == null || request.getPassword().isBlank()
                || !passwordEncoder.matches(request.getPassword(), user.getPasswordHash()))) {
            throw new BadRequestException("Current password is incorrect");
        }

        Instant now = Instant.now();
        List<HealthProfile> profiles = healthProfileRepository.findAllByUserId(user.getId());
        for (HealthProfile profile : profiles) {
            if (profile.getFamily() == null) {
                cancelPersonalOperationalDependencies(profile.getId());
                profile.setDeletedAt(now);
                profile.setUser(null);
                profile.setFullName("Deleted profile");
                profile.setDateOfBirth(null);
                profile.setGender(null);
                profile.setAvatarUrl(null);
                profilePrivacyGrantRepository.revokeActiveGrantsForProfile(profile.getId(), now);
            } else {
                // Shared family profiles stay readable by remaining family members.
                profile.setUser(null);
            }
        }
        if (!profiles.isEmpty()) {
            healthProfileRepository.saveAll(profiles);
        }

        familyMemberRepository.deleteAllByUserId(user.getId());
        userGroupMembershipRepository.deleteAllByUserId(user.getId());
        refreshTokenSessionService.revokeAll(user);

        user.setEmail("deleted+" + user.getId() + "@invalid.medicare.local");
        user.setPasswordHash(null);
        user.setFullName(ANONYMOUS_NAME);
        user.setPhone(null);
        user.setAvatarUrl(null);
        user.setDateOfBirth(null);
        user.setGender(null);
        user.setRole(Role.USER);
        user.setIsVerified(false);
        user.setIsActive(false);
        user.setVerificationToken(null);
        user.setResetPasswordToken(null);
        user.setResetPasswordExpiry(null);
        userRepository.save(user);
        log.info("Account anonymized and access revoked");
    }

    private void cancelPersonalOperationalDependencies(Long profileId) {
        List<Appointment> appointments = appointmentRepository.findAllByHealthProfileId(profileId);
        List<Appointment> changedAppointments = new ArrayList<>();
        for (Appointment appointment : appointments) {
            if (appointment.getStatus() == AppointmentStatus.SCHEDULED) {
                appointment.setStatus(AppointmentStatus.CANCELLED);
                changedAppointments.add(appointment);
            }
        }
        if (!changedAppointments.isEmpty()) {
            appointmentRepository.saveAll(changedAppointments);
        }

        List<BookingRequest> bookings = bookingRequestRepository.findAllByHealthProfileId(profileId);
        List<BookingRequest> changedBookings = new ArrayList<>();
        for (BookingRequest booking : bookings) {
            BookingStatus status = booking.getStatus();
            if (status == BookingStatus.PENDING || status == BookingStatus.APPROVED
                    || status == BookingStatus.ACTIVE || status == BookingStatus.RESTRICTED) {
                booking.setStatus(BookingStatus.CANCELLED);
                booking.setCancellationReason("Hồ sơ sức khỏe đã bị xóa");
                changedBookings.add(booking);
            }
        }
        if (!changedBookings.isEmpty()) {
            bookingRequestRepository.saveAll(changedBookings);
        }

        List<Medication> medications = medicationRepository.findAllByHealthProfileId(profileId);
        List<Medication> changedMedications = new ArrayList<>();
        for (Medication medication : medications) {
            if (medication.getStatus() == MedicationStatus.ACTIVE) {
                medication.setStatus(MedicationStatus.CANCELLED);
                changedMedications.add(medication);
            }
        }
        if (!changedMedications.isEmpty()) {
            medicationRepository.saveAll(changedMedications);
        }
    }
}
