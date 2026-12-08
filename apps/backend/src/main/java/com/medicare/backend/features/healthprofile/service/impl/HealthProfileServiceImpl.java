package com.medicare.backend.features.healthprofile.service.impl;

import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.core.api.PageResponse;
import com.medicare.backend.core.exception.ResourceNotFoundException;
import com.medicare.backend.core.exception.DuplicateResourceException;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.repository.UserRepository;
import com.medicare.backend.features.family.context.FamilyRequestContext;
import com.medicare.backend.features.family.entity.Family;
import com.medicare.backend.features.family.entity.FamilyMember;
import com.medicare.backend.features.family.enums.FamilyRole;
import com.medicare.backend.features.family.repository.FamilyRepository;
import com.medicare.backend.features.family.repository.FamilyMemberRepository;
import com.medicare.backend.features.family.util.FamilySecurityUtil;
import com.medicare.backend.features.appointment.entity.Appointment;
import com.medicare.backend.features.appointment.enums.AppointmentStatus;
import com.medicare.backend.features.appointment.repository.AppointmentRepository;
import com.medicare.backend.features.booking.entity.BookingRequest;
import com.medicare.backend.features.booking.enums.BookingStatus;
import com.medicare.backend.features.booking.repository.BookingRequestRepository;
import com.medicare.backend.features.growth.entity.GrowthRecord;
import com.medicare.backend.features.growth.repository.GrowthRecordRepository;
import com.medicare.backend.features.healthprofile.dto.request.HealthProfileCreateRequest;
import com.medicare.backend.features.healthprofile.dto.request.HealthProfileUpdateRequest;
import com.medicare.backend.features.healthprofile.dto.request.HealthProfileFullUpdateRequest;
import com.medicare.backend.features.healthprofile.dto.request.MedicalInfoUpdateRequest;
import com.medicare.backend.features.healthprofile.dto.response.HealthProfileResponse;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import com.medicare.backend.features.healthprofile.entity.ProfilePrivacyGrant;
import com.medicare.backend.features.healthprofile.enums.PrivacyAccessLevel;
import com.medicare.backend.features.healthprofile.mapper.HealthProfileMapper;
import com.medicare.backend.features.healthprofile.repository.HealthProfileRepository;
import com.medicare.backend.features.healthprofile.repository.ProfilePrivacyGrantRepository;
import com.medicare.backend.features.healthprofile.service.HealthProfileService;
import com.medicare.backend.features.medication.entity.Medication;
import com.medicare.backend.features.medication.enums.MedicationStatus;
import com.medicare.backend.features.medication.repository.MedicationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class HealthProfileServiceImpl implements HealthProfileService {

    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final int MAX_PROFILE_NAME_LENGTH = 100;
    private static final int MAX_RELATIONSHIP_LENGTH = 50;
    private static final int MAX_PROFILE_NOTE_LENGTH = 2000;
    private static final int MAX_AVATAR_URL_LENGTH = 500;
    private static final int MAX_EMERGENCY_NAME_LENGTH = 100;
    private static final int MAX_EMERGENCY_PHONE_LENGTH = 20;

    private final HealthProfileRepository healthProfileRepository;
    private final UserRepository userRepository;
    private final FamilyRepository familyRepository;
    private final HealthProfileMapper healthProfileMapper;
    private final GrowthRecordRepository growthRecordRepository;
    private final FamilySecurityUtil familySecurityUtil;
    private final FamilyMemberRepository familyMemberRepository;
    private final ProfilePrivacyGrantRepository profilePrivacyGrantRepository;
    private final AppointmentRepository appointmentRepository;
    private final BookingRequestRepository bookingRequestRepository;
    private final MedicationRepository medicationRepository;
    private final CacheManager cacheManager;

    @Override
    @Transactional
    public HealthProfileResponse createDependentProfile(Long userId, com.medicare.backend.features.healthprofile.dto.request.CreateDependentRequest request) {
        requirePositiveUserId(userId);
        requirePositiveFamilyId(request != null ? request.getFamilyId() : null);
        validateProfileTextLengths(request.getFullName(), request.getRelationship(), null, null, null, null, null, null);
        Family family = familyRepository.findByIdForUpdate(request.getFamilyId())
                .orElseThrow(() -> new ResourceNotFoundException("Family", "id", request.getFamilyId().toString()));

        familySecurityUtil.checkUserBelongsToFamily(request.getFamilyId());

        FamilyMember requester = familyMemberRepository.findByFamilyIdAndUserId(request.getFamilyId(), userId)
                .orElseThrow(() -> new AccessDeniedException("User is not a member of this family"));
        if (requester.getRole() != FamilyRole.OWNER && requester.getRole() != FamilyRole.ADMIN) {
            throw new AccessDeniedException("Only family owners and admins can create dependent profiles");
        }
        if (request.getDateOfBirth() != null && request.getDateOfBirth().isAfter(LocalDate.now(BUSINESS_ZONE))) {
            throw new BadRequestException("Date of birth cannot be in the future");
        }

        HealthProfile dependentProfile = HealthProfile.builder()
                .user(null)
                .family(family)
                .fullName(normalizeRequiredText(request.getFullName(), "Full name is required"))
                .dateOfBirth(request.getDateOfBirth())
                .gender(request.getGender())
                .relationship(normalizeOptionalText(request.getRelationship()))
                .isChild(true)
                .build();

        dependentProfile = healthProfileRepository.save(dependentProfile);
        return healthProfileMapper.toResponse(dependentProfile);
    }

    @Override
    @Transactional
    public HealthProfileResponse createHealthProfile(Long userId, HealthProfileCreateRequest request) {
        if (request == null) {
            throw new BadRequestException("Health profile creation request is required");
        }
        if (request.getFamilyId() != null) {
            requirePositiveFamilyId(request.getFamilyId());
        }
        validateProfileTextLengths(request.getFullName(), request.getRelationship(), request.getNotes(),
                request.getAvatarUrl(), request.getAllergies(), request.getChronicDiseases(), null, null);
        requirePositiveUserId(userId);
        User user = userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", userId.toString()));
        validateDateOfBirth(request.getDateOfBirth());

        if (Boolean.TRUE.equals(request.getIsChild())) {
            throw new BadRequestException("Vui lòng sử dụng luồng tạo hồ sơ người phụ thuộc");
        }
        Family family = null;
        if (request.getFamilyId() != null) {
            familySecurityUtil.checkUserBelongsToFamily(request.getFamilyId());
            family = familyRepository.findByIdForUpdate(request.getFamilyId())
                    .orElseThrow(() -> new ResourceNotFoundException("Family", "id", request.getFamilyId().toString()));
            if (!Boolean.TRUE.equals(request.getIsChild()) && healthProfileRepository.existsByUserIdAndFamilyIdAndDeletedAtIsNull(userId, request.getFamilyId())) {
                throw new DuplicateResourceException("HealthProfile", "userId/familyId", userId + "/" + request.getFamilyId());
            }
        } else if (!Boolean.TRUE.equals(request.getIsChild()) && healthProfileRepository.existsByUserIdAndFamilyIsNullAndDeletedAtIsNull(userId)) {
            throw new DuplicateResourceException("HealthProfile", "userId", userId.toString());
        }

        HealthProfile healthProfile = HealthProfile.builder()
                .user(user)
                .family(family)
                .fullName(normalizeRequiredText(request.getFullName(), "Họ và tên không được để trống"))
                .dateOfBirth(request.getDateOfBirth())
                .gender(request.getGender())
                .relationship(normalizeOptionalText(request.getRelationship()))
                .bloodType(request.getBloodType())
                .allergies(normalizeOptionalText(request.getAllergies()))
                .chronicDiseases(normalizeOptionalText(request.getChronicDiseases()))
                .notes(normalizeOptionalText(request.getNotes()))
                .avatarUrl(normalizeOptionalText(request.getAvatarUrl()))
                .isChild(request.getIsChild() != null ? request.getIsChild() : false)
                .build();

        HealthProfile savedProfile;
        try {
            savedProfile = healthProfileRepository.save(healthProfile);
        } catch (org.springframework.dao.DataIntegrityViolationException ex) {
            throw new DuplicateResourceException("HealthProfile", "userId", userId.toString());
        }
        if (family == null && !Boolean.TRUE.equals(savedProfile.getIsChild())) {
            provisionViewGrants(savedProfile, user);
        }
        syncAccountFromPersonalProfile(savedProfile);
        return enrichWithHeightAndWeight(healthProfileMapper.toResponse(savedProfile));
    }

    @Override
    @Transactional(readOnly = true)
    public List<HealthProfileResponse> getFamilyHealthProfiles(Long familyId) {
        requirePositiveFamilyId(familyId);
        familySecurityUtil.checkUserBelongsToFamily(familyId);

        List<HealthProfile> profiles = deduplicateMemberProfiles(
                healthProfileRepository.findReadableByFamilyIdAndDeletedAtIsNull(familyId), familyId);
        List<HealthProfileResponse> responses = profiles.stream()
                .map(healthProfileMapper::toResponse)
                .collect(Collectors.toList());

        enrichFamilyProfileResponses(responses);
        return responses;
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<HealthProfileResponse> getFamilyHealthProfilesPage(Long familyId, Pageable pageable) {
        requirePositiveFamilyId(familyId);
        familySecurityUtil.checkUserBelongsToFamily(familyId);
        Page<HealthProfileResponse> responsePage = healthProfileRepository
                .findReadablePageByFamilyIdAndDeletedAtIsNull(familyId, pageable)
                .map(healthProfileMapper::toResponse);
        enrichFamilyProfileResponses(responsePage.getContent());
        return PageResponse.of(responsePage);
    }

    private void enrichFamilyProfileResponses(List<HealthProfileResponse> responses) {
        if (responses.isEmpty()) {
            return;
        }

        List<Long> profileIds = responses.stream()
                .map(HealthProfileResponse::getId)
                .filter(java.util.Objects::nonNull)
                .toList();
        if (profileIds.isEmpty()) {
            return;
        }
        Map<Long, GrowthRecord> latestHeights = indexGrowthRecords(
                growthRecordRepository.findLatestHeightByHealthProfileIds(profileIds));
        Map<Long, GrowthRecord> latestWeights = indexGrowthRecords(
                growthRecordRepository.findLatestWeightByHealthProfileIds(profileIds));

        responses.forEach(response -> applyLatestMetrics(
                response, latestHeights.get(response.getId()), latestWeights.get(response.getId())));
    }

    private List<HealthProfile> deduplicateMemberProfiles(List<HealthProfile> profiles, Long familyId) {
        Map<Long, HealthProfile> selectedByUserId = new LinkedHashMap<>();
        List<HealthProfile> result = new ArrayList<>();

        for (HealthProfile profile : profiles) {
            User profileUser = profile.getUser();
            if (profileUser == null || profileUser.getId() == null || Boolean.TRUE.equals(profile.getIsChild())) {
                result.add(profile);
                continue;
            }

            Long userId = profileUser.getId();
            HealthProfile selected = selectedByUserId.get(userId);
            if (selected == null) {
                selectedByUserId.put(userId, profile);
                result.add(profile);
            } else if (selected.getFamily() == null && profile.getFamily() != null
                    && java.util.Objects.equals(familyId, profile.getFamily().getId())) {
                selectedByUserId.put(userId, profile);
                result.set(result.indexOf(selected), profile);
            }
        }
        return result;
    }
    @Override
    @Transactional(readOnly = true)
    public HealthProfileResponse getHealthProfileById(Long id) {
        requirePositiveProfileId(id);
        HealthProfile healthProfile = familySecurityUtil.checkCanReadHealthProfile(id);
        return enrichWithHeightAndWeight(healthProfileMapper.toResponse(healthProfile));
    }

    @Override
    @Transactional
    public HealthProfileResponse updateHealthProfile(Long id, HealthProfileUpdateRequest request) {
        if (request == null) {
            throw new BadRequestException("Health profile update request is required");
        }
        requirePositiveProfileId(id);
        validateProfileTextLengths(request.getFullName(), request.getRelationship(), request.getNotes(),
                request.getAvatarUrl(), null, null, null, null);
        familySecurityUtil.checkCanWriteHealthProfile(id);
        validateDateOfBirth(request.getDateOfBirth());

        HealthProfile healthProfile = healthProfileRepository.findByIdForUpdateAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ResourceNotFoundException("HealthProfile", "id", id.toString()));

        healthProfile.setFullName(normalizeRequiredText(request.getFullName(), "Họ và tên không được để trống"));
        healthProfile.setDateOfBirth(request.getDateOfBirth());
        healthProfile.setGender(request.getGender());
        healthProfile.setRelationship(normalizeOptionalText(request.getRelationship()));
        healthProfile.setNotes(normalizeOptionalText(request.getNotes()));
        healthProfile.setAvatarUrl(normalizeOptionalText(request.getAvatarUrl()));

        // Profile ownership/type changes require a dedicated business workflow.

        HealthProfile updatedProfile = healthProfileRepository.save(healthProfile);
        saveHeightAndWeight(updatedProfile, request.getHeight(), request.getWeight());
        syncAccountFromPersonalProfile(updatedProfile);
        return enrichWithHeightAndWeight(healthProfileMapper.toResponse(updatedProfile));
    }

    @Override
    @Transactional
    public HealthProfileResponse updateFullHealthProfile(Long id, HealthProfileFullUpdateRequest request) {
        if (request == null) {
            throw new BadRequestException("Full health profile update request is required");
        }
        requirePositiveProfileId(id);
        validateProfileTextLengths(request.getFullName(), request.getRelationship(), request.getNotes(),
                request.getAvatarUrl(), request.getAllergies(), request.getChronicDiseases(),
                request.getEmergencyContactName(), request.getEmergencyContactPhone());
        familySecurityUtil.checkCanWriteHealthProfile(id);
        validateDateOfBirth(request.getDateOfBirth());

        HealthProfile healthProfile = healthProfileRepository.findByIdForUpdateAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ResourceNotFoundException("HealthProfile", "id", id.toString()));

        healthProfile.setFullName(normalizeRequiredText(request.getFullName(), "Họ và tên không được để trống"));
        healthProfile.setDateOfBirth(request.getDateOfBirth());
        healthProfile.setGender(request.getGender());
        healthProfile.setRelationship(normalizeOptionalText(request.getRelationship()));
        healthProfile.setNotes(normalizeOptionalText(request.getNotes()));
        healthProfile.setAvatarUrl(normalizeOptionalText(request.getAvatarUrl()));
        healthProfile.setBloodType(request.getBloodType());
        healthProfile.setAllergies(normalizeOptionalText(request.getAllergies()));
        healthProfile.setChronicDiseases(normalizeOptionalText(request.getChronicDiseases()));
        healthProfile.setEmergencyContactName(normalizeOptionalText(request.getEmergencyContactName()));
        healthProfile.setEmergencyContactPhone(normalizeOptionalText(request.getEmergencyContactPhone()));

        HealthProfile updatedProfile = healthProfileRepository.save(healthProfile);
        saveHeightAndWeight(updatedProfile, request.getHeight(), request.getWeight());
        syncAccountFromPersonalProfile(updatedProfile);
        return enrichWithHeightAndWeight(healthProfileMapper.toResponse(updatedProfile));
    }

    /**
     * The personal profile and the account describe the same person, so the
     * account keeps the name, birth date and gender entered on the profile.
     */
    private void syncAccountFromPersonalProfile(HealthProfile profile) {
        User owner = profile.getUser();
        if (owner == null || profile.getFamily() != null || Boolean.TRUE.equals(profile.getIsChild())) {
            return;
        }
        owner.setFullName(profile.getFullName());
        if (profile.getDateOfBirth() != null) {
            owner.setDateOfBirth(profile.getDateOfBirth());
        }
        if (profile.getGender() != null) {
            owner.setGender(profile.getGender());
        }
        userRepository.save(owner);
    }

    @Override
    @Transactional
    public void deleteHealthProfile(Long id) {
        requirePositiveProfileId(id);
        familySecurityUtil.checkCanWriteHealthProfile(id);

        HealthProfile healthProfile = healthProfileRepository.findByIdForUpdateAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ResourceNotFoundException("HealthProfile", "id", id.toString()));

        Instant now = Instant.now();
        List<Long> familyIds = familySecurityUtil.getFamilyIdsForProfile(healthProfile);

        healthProfile.setDeletedAt(now);
        profilePrivacyGrantRepository.revokeActiveGrantsForProfile(id, now);
        healthProfileRepository.save(healthProfile);

        // Cancel only nonterminal operational dependencies
        List<Appointment> appointments = appointmentRepository.findAllByHealthProfileId(id);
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

        List<BookingRequest> bookingRequests = bookingRequestRepository.findAllByHealthProfileId(id);
        List<BookingRequest> changedBookings = new ArrayList<>();
        for (BookingRequest booking : bookingRequests) {
            BookingStatus status = booking.getStatus();
            if (status == BookingStatus.PENDING || status == BookingStatus.APPROVED ||
                status == BookingStatus.ACTIVE || status == BookingStatus.RESTRICTED) {
                booking.setStatus(BookingStatus.CANCELLED);
                booking.setCancellationReason("Hồ sơ sức khỏe đã bị xóa");
                changedBookings.add(booking);
            }
        }
        if (!changedBookings.isEmpty()) {
            bookingRequestRepository.saveAll(changedBookings);
        }

        List<Medication> medications = medicationRepository.findAllByHealthProfileId(id);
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

        if (cacheManager != null) {
            Cache cache = cacheManager.getCache("dashboard");
            if (cache != null && familyIds != null) {
                for (Long familyId : familyIds) {
                    if (familyId != null) {
                        cache.evict(familyId);
                    }
                }
            }
        }
    }

    @Override
    @Transactional
    public HealthProfileResponse updateMedicalInfo(Long id, MedicalInfoUpdateRequest request) {
        if (request == null) {
            throw new BadRequestException("Medical info update request is required");
        }
        requirePositiveProfileId(id);
        validateProfileTextLengths(null, null, null, null, request.getAllergies(),
                request.getChronicDiseases(), request.getEmergencyContactName(), request.getEmergencyContactPhone());
        familySecurityUtil.checkCanWriteHealthProfile(id);

        HealthProfile healthProfile = healthProfileRepository.findByIdForUpdateAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ResourceNotFoundException("HealthProfile", "id", id.toString()));

        healthProfile.setBloodType(request.getBloodType());
        healthProfile.setAllergies(normalizeOptionalText(request.getAllergies()));
        healthProfile.setChronicDiseases(normalizeOptionalText(request.getChronicDiseases()));
        healthProfile.setEmergencyContactName(normalizeOptionalText(request.getEmergencyContactName()));
        healthProfile.setEmergencyContactPhone(normalizeOptionalText(request.getEmergencyContactPhone()));

        HealthProfile updatedProfile = healthProfileRepository.save(healthProfile);
        return enrichWithHeightAndWeight(healthProfileMapper.toResponse(updatedProfile));
    }

    @Override
    @Transactional
    public HealthProfileResponse getMyHealthProfile(Long userId) {
        requirePositiveUserId(userId);
        HealthProfile profile = healthProfileRepository.findFirstByUserIdAndFamilyIsNullAndIsChildFalseAndDeletedAtIsNull(userId)
                .orElseThrow(() -> new ResourceNotFoundException("HealthProfile", "userId", userId.toString()));
        
        return enrichWithHeightAndWeight(healthProfileMapper.toResponse(profile));
    }

    private void requirePositiveUserId(Long userId) {
        if (userId == null || userId <= 0L) {
            throw new BadRequestException("User id must be positive");
        }
    }

    private void requirePositiveFamilyId(Long familyId) {
        if (familyId == null || familyId <= 0L) {
            throw new BadRequestException("Family id must be positive");
        }
    }

    private HealthProfileResponse enrichWithHeightAndWeight(HealthProfileResponse response) {
        if (response == null) return null;
        GrowthRecord latestHeight = growthRecordRepository
                .findFirstByHealthProfileIdAndHeightCmIsNotNullOrderByRecordDateDescIdDesc(response.getId())
                .orElse(null);
        GrowthRecord latestWeight = growthRecordRepository
                .findFirstByHealthProfileIdAndWeightKgIsNotNullOrderByRecordDateDescIdDesc(response.getId())
                .orElse(null);
        applyLatestMetrics(response, latestHeight, latestWeight);
        return response;
    }

    private void requirePositiveProfileId(Long profileId) {
        if (profileId == null || profileId <= 0L) {
            throw new BadRequestException("Health profile id must be positive");
        }
    }

    private void validateProfileTextLengths(
            String fullName,
            String relationship,
            String notes,
            String avatarUrl,
            String allergies,
            String chronicDiseases,
            String emergencyContactName,
            String emergencyContactPhone) {
        validateMaxLength(fullName, MAX_PROFILE_NAME_LENGTH, "Full name must not exceed 100 characters");
        validateMaxLength(relationship, MAX_RELATIONSHIP_LENGTH, "Relationship must not exceed 50 characters");
        validateMaxLength(notes, MAX_PROFILE_NOTE_LENGTH, "Notes must not exceed 2000 characters");
        validateMaxLength(allergies, MAX_PROFILE_NOTE_LENGTH, "Allergies must not exceed 2000 characters");
        validateMaxLength(chronicDiseases, MAX_PROFILE_NOTE_LENGTH, "Chronic diseases must not exceed 2000 characters");
        validateMaxLength(avatarUrl, MAX_AVATAR_URL_LENGTH, "Avatar URL must not exceed 500 characters");
        validateMaxLength(emergencyContactName, MAX_EMERGENCY_NAME_LENGTH,
                "Emergency contact name must not exceed 100 characters");
        validateMaxLength(emergencyContactPhone, MAX_EMERGENCY_PHONE_LENGTH,
                "Emergency contact phone must not exceed 20 characters");
    }

    private void validateMaxLength(String value, int maxLength, String message) {
        if (value != null && value.length() > maxLength) {
            throw new BadRequestException(message);
        }
    }

    private Map<Long, GrowthRecord> indexGrowthRecords(List<GrowthRecord> records) {
        Map<Long, GrowthRecord> indexed = new HashMap<>();
        records.forEach(record -> {
            if (record != null && record.getHealthProfile() != null && record.getHealthProfile().getId() != null) {
                indexed.put(record.getHealthProfile().getId(), record);
            }
        });
        return indexed;
    }

    private void applyLatestMetrics(HealthProfileResponse response, GrowthRecord latestHeight, GrowthRecord latestWeight) {
        if (response == null) return;
        if (latestHeight != null) response.setHeight(latestHeight.getHeightCm());
        if (latestWeight != null) response.setWeight(latestWeight.getWeightKg());
    }

    private void provisionViewGrants(HealthProfile profile, User owner) {
        List<Family> ownerFamilies = familyMemberRepository.findAllByUserIdWithFamily(owner.getId()).stream()
                .map(FamilyMember::getFamily)
                .filter(family -> family != null && family.getId() != null)
                .collect(Collectors.toMap(
                        Family::getId,
                        family -> family,
                        (first, ignored) -> first
                ))
                .values()
                .stream()
                .toList();

        if (ownerFamilies.isEmpty()) {
            return;
        }

        List<Long> familyIds = ownerFamilies.stream()
                .map(Family::getId)
                .toList();

        Map<Long, ProfilePrivacyGrant> existingGrants = profilePrivacyGrantRepository
                .findAllByProfileIdAndFamilyIdIn(profile.getId(), familyIds)
                .stream()
                .collect(Collectors.toMap(
                        grant -> grant.getFamily().getId(),
                        grant -> grant,
                        (first, ignored) -> first
                ));

        List<ProfilePrivacyGrant> grants = ownerFamilies.stream()
                .map(family -> {
                    ProfilePrivacyGrant grant = existingGrants.getOrDefault(family.getId(), ProfilePrivacyGrant.builder()
                            .profile(profile)
                            .family(family)
                            .accessLevel(PrivacyAccessLevel.VIEW)
                            .build());
                    grant.setAccessLevel(PrivacyAccessLevel.VIEW);
                    grant.setRevokedAt(null);
                    return grant;
                })
                .toList();

        profilePrivacyGrantRepository.saveAll(grants);
    }

    private void saveHeightAndWeight(HealthProfile profile, java.math.BigDecimal height, java.math.BigDecimal weight) {
        if (height == null && weight == null) return;

        java.time.LocalDate today = java.time.LocalDate.now(BUSINESS_ZONE);
        GrowthRecord record = growthRecordRepository
                .findByHealthProfileIdAndRecordDate(profile.getId(), today)
                .orElse(null);

        if (record == null) {
            java.math.BigDecimal bmi = null;
            if (height != null && weight != null && height.compareTo(java.math.BigDecimal.ZERO) > 0) {
                java.math.BigDecimal heightM = height.divide(new java.math.BigDecimal("100"), 4, java.math.RoundingMode.HALF_UP);
                bmi = weight.divide(heightM.multiply(heightM), 1, java.math.RoundingMode.HALF_UP);
            }

            record = GrowthRecord.builder()
                    .healthProfile(profile)
                    .recordDate(today)
                    .heightCm(height)
                    .weightKg(weight)
                    .bmi(bmi)
                    .notes("Cập nhật từ hồ sơ")
                    .build();
        } else {
            if (height != null) record.setHeightCm(height);
            if (weight != null) record.setWeightKg(weight);

            java.math.BigDecimal currentHeight = record.getHeightCm();
            java.math.BigDecimal currentWeight = record.getWeightKg();
            if (currentHeight != null && currentWeight != null && currentHeight.compareTo(java.math.BigDecimal.ZERO) > 0) {
                java.math.BigDecimal heightM = currentHeight.divide(new java.math.BigDecimal("100"), 4, java.math.RoundingMode.HALF_UP);
                record.setBmi(currentWeight.divide(heightM.multiply(heightM), 1, java.math.RoundingMode.HALF_UP));
            } else {
                record.setBmi(null);
            }
        }

        growthRecordRepository.save(record);
    }

    private void validateDateOfBirth(java.time.LocalDate dateOfBirth) {
        if (dateOfBirth != null && dateOfBirth.isAfter(java.time.LocalDate.now(BUSINESS_ZONE))) {
            throw new BadRequestException("Date of birth cannot be in the future");
        }
    }

    private String normalizeRequiredText(String value, String message) {
        String normalized = normalizeOptionalText(value);
        if (normalized == null) {
            throw new BadRequestException(message);
        }
        return normalized;
    }

    private String normalizeOptionalText(String value) {
        if (value == null) {
            return null;
        }
        String normalized = value.trim();
        return normalized.isEmpty() ? null : normalized;
    }
}
