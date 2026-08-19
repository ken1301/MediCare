package com.carenest.backend.features.healthprofile.service.impl;

import com.carenest.backend.core.exception.BadRequestException;
import com.carenest.backend.core.exception.ResourceNotFoundException;
import com.carenest.backend.core.exception.DuplicateResourceException;
import com.carenest.backend.features.auth.entity.User;
import com.carenest.backend.features.auth.repository.UserRepository;
import com.carenest.backend.features.family.context.FamilyRequestContext;
import com.carenest.backend.features.family.entity.Family;
import com.carenest.backend.features.family.entity.FamilyMember;
import com.carenest.backend.features.family.enums.FamilyRole;
import com.carenest.backend.features.family.repository.FamilyRepository;
import com.carenest.backend.features.family.repository.FamilyMemberRepository;
import com.carenest.backend.features.family.util.FamilySecurityUtil;
import com.carenest.backend.features.healthprofile.dto.request.HealthProfileCreateRequest;
import com.carenest.backend.features.healthprofile.dto.request.HealthProfileUpdateRequest;
import com.carenest.backend.features.healthprofile.dto.request.MedicalInfoUpdateRequest;
import com.carenest.backend.features.healthprofile.dto.response.HealthProfileResponse;
import com.carenest.backend.features.healthprofile.entity.HealthProfile;
import com.carenest.backend.features.healthprofile.mapper.HealthProfileMapper;
import com.carenest.backend.features.healthprofile.repository.HealthProfileRepository;
import com.carenest.backend.features.healthprofile.repository.ProfilePrivacyGrantRepository;
import com.carenest.backend.features.healthprofile.entity.ProfilePrivacyGrant;
import com.carenest.backend.features.healthprofile.enums.PrivacyAccessLevel;
import com.carenest.backend.features.healthprofile.service.HealthProfileService;
import com.carenest.backend.features.growth.repository.GrowthRecordRepository;
import com.carenest.backend.features.growth.entity.GrowthRecord;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class HealthProfileServiceImpl implements HealthProfileService {

    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final HealthProfileRepository healthProfileRepository;
    private final UserRepository userRepository;
    private final FamilyRepository familyRepository;
    private final HealthProfileMapper healthProfileMapper;
    private final GrowthRecordRepository growthRecordRepository;
    private final FamilySecurityUtil familySecurityUtil;
    private final FamilyMemberRepository familyMemberRepository;
    private final ProfilePrivacyGrantRepository profilePrivacyGrantRepository;

    @Override
    @Transactional
    public HealthProfileResponse createDependentProfile(Long userId, com.carenest.backend.features.healthprofile.dto.request.CreateDependentRequest request) {
        familySecurityUtil.checkUserBelongsToFamily(request.getFamilyId());

        FamilyMember requester = familyMemberRepository.findByFamilyIdAndUserId(request.getFamilyId(), userId)
                .orElseThrow(() -> new AccessDeniedException("User is not a member of this family"));
        if (requester.getRole() != FamilyRole.OWNER && requester.getRole() != FamilyRole.ADMIN) {
            throw new AccessDeniedException("Only family owners and admins can create dependent profiles");
        }
        if (request.getDateOfBirth() != null && request.getDateOfBirth().isAfter(LocalDate.now(BUSINESS_ZONE))) {
            throw new BadRequestException("Date of birth cannot be in the future");
        }
        
        Family family = familyRepository.findById(request.getFamilyId())
                .orElseThrow(() -> new ResourceNotFoundException("Family", "id", request.getFamilyId().toString()));

        HealthProfile dependentProfile = HealthProfile.builder()
                .user(null)
                .family(family)
                .fullName(request.getFullName())
                .dateOfBirth(request.getDateOfBirth())
                .gender(request.getGender())
                .relationship(request.getRelationship())
                .isChild(true)
                .build();

        dependentProfile = healthProfileRepository.save(dependentProfile);
        return healthProfileMapper.toResponse(dependentProfile);
    }

    @Override
    @Transactional
    public HealthProfileResponse createHealthProfile(Long userId, HealthProfileCreateRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", userId.toString()));
        validateDateOfBirth(request.getDateOfBirth());

        if (Boolean.TRUE.equals(request.getIsChild())) {
            throw new BadRequestException("Vui lòng sử dụng luồng tạo hồ sơ người phụ thuộc");
        }

        Family family = null;
        if (request.getFamilyId() != null) {
            familySecurityUtil.checkUserBelongsToFamily(request.getFamilyId());
            family = familyRepository.findById(request.getFamilyId())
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
                .fullName(request.getFullName())
                .dateOfBirth(request.getDateOfBirth())
                .gender(request.getGender())
                .relationship(request.getRelationship())
                .bloodType(request.getBloodType())
                .allergies(request.getAllergies())
                .chronicDiseases(request.getChronicDiseases())
                .notes(request.getNotes())
                .avatarUrl(request.getAvatarUrl())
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
        return enrichWithHeightAndWeight(healthProfileMapper.toResponse(savedProfile));
    }

    @Override
    @Transactional(readOnly = true)
    public List<HealthProfileResponse> getFamilyHealthProfiles(Long familyId) {
        familySecurityUtil.checkUserBelongsToFamily(familyId);

        if (!familyRepository.existsById(familyId)) {
            throw new ResourceNotFoundException("Family", "id", familyId.toString());
        }

        List<HealthProfile> profiles = healthProfileRepository.findReadableByFamilyIdAndDeletedAtIsNull(familyId);
        return profiles.stream()
                .map(healthProfileMapper::toResponse)
                .map(this::enrichWithHeightAndWeight)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public HealthProfileResponse getHealthProfileById(Long id) {
        familySecurityUtil.checkCanReadHealthProfile(id);

        HealthProfile healthProfile = healthProfileRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ResourceNotFoundException("HealthProfile", "id", id.toString()));
        return enrichWithHeightAndWeight(healthProfileMapper.toResponse(healthProfile));
    }

    @Override
    @Transactional
    public HealthProfileResponse updateHealthProfile(Long id, HealthProfileUpdateRequest request) {
        familySecurityUtil.checkCanWriteHealthProfile(id);
        validateDateOfBirth(request.getDateOfBirth());

        HealthProfile healthProfile = healthProfileRepository.findByIdForUpdateAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ResourceNotFoundException("HealthProfile", "id", id.toString()));

        healthProfile.setFullName(request.getFullName());
        healthProfile.setDateOfBirth(request.getDateOfBirth());
        healthProfile.setGender(request.getGender());
        healthProfile.setRelationship(request.getRelationship());
        healthProfile.setNotes(request.getNotes());
        healthProfile.setAvatarUrl(request.getAvatarUrl());

        // Profile ownership/type changes require a dedicated business workflow.

        HealthProfile updatedProfile = healthProfileRepository.save(healthProfile);
        saveHeightAndWeight(updatedProfile, request.getHeight(), request.getWeight());
        return enrichWithHeightAndWeight(healthProfileMapper.toResponse(updatedProfile));
    }

    @Override
    @Transactional
    public void deleteHealthProfile(Long id) {
        familySecurityUtil.checkCanWriteHealthProfile(id);

        HealthProfile healthProfile = healthProfileRepository.findByIdForUpdateAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ResourceNotFoundException("HealthProfile", "id", id.toString()));

        healthProfile.setDeletedAt(Instant.now());
        profilePrivacyGrantRepository.revokeActiveGrantsForProfile(id, Instant.now());
        healthProfileRepository.save(healthProfile);
    }

    @Override
    @Transactional
    public HealthProfileResponse updateMedicalInfo(Long id, MedicalInfoUpdateRequest request) {
        familySecurityUtil.checkCanWriteHealthProfile(id);

        HealthProfile healthProfile = healthProfileRepository.findByIdForUpdateAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ResourceNotFoundException("HealthProfile", "id", id.toString()));

        healthProfile.setBloodType(request.getBloodType());
        healthProfile.setAllergies(request.getAllergies());
        healthProfile.setChronicDiseases(request.getChronicDiseases());
        healthProfile.setEmergencyContactName(request.getEmergencyContactName());
        healthProfile.setEmergencyContactPhone(request.getEmergencyContactPhone());

        HealthProfile updatedProfile = healthProfileRepository.save(healthProfile);
        return enrichWithHeightAndWeight(healthProfileMapper.toResponse(updatedProfile));
    }

    @Override
    @Transactional
    public HealthProfileResponse getMyHealthProfile(Long userId) {
        HealthProfile profile = healthProfileRepository.findFirstByUserIdAndFamilyIsNullAndIsChildFalseAndDeletedAtIsNull(userId)
                .orElseThrow(() -> new ResourceNotFoundException("HealthProfile", "userId", userId.toString()));
        
        return enrichWithHeightAndWeight(healthProfileMapper.toResponse(profile));
    }

    private HealthProfileResponse enrichWithHeightAndWeight(HealthProfileResponse response) {
        if (response == null) return null;
        List<GrowthRecord> growthRecords = growthRecordRepository.findByHealthProfileIdOrderByRecordDateDesc(response.getId());
        if (!growthRecords.isEmpty()) {
            GrowthRecord latest = growthRecords.get(0);
            response.setHeight(latest.getHeightCm());
            response.setWeight(latest.getWeightKg());
        }
        return response;
    }

    private void provisionViewGrants(HealthProfile profile, User owner) {
        familyMemberRepository.findAllByUserId(owner.getId()).stream()
                .filter(member -> member.getFamily() != null && member.getFamily().getId() != null)
                .forEach(member -> {
                    ProfilePrivacyGrant grant = profilePrivacyGrantRepository
                            .findByProfileIdAndFamilyId(profile.getId(), member.getFamily().getId())
                            .orElseGet(() -> ProfilePrivacyGrant.builder()
                                    .profile(profile)
                                    .family(member.getFamily())
                                    .accessLevel(PrivacyAccessLevel.VIEW)
                                    .build());
                    grant.setAccessLevel(PrivacyAccessLevel.VIEW);
                    grant.setRevokedAt(null);
                    profilePrivacyGrantRepository.save(grant);
                });
    }

    private void saveHeightAndWeight(HealthProfile profile, java.math.BigDecimal height, java.math.BigDecimal weight) {
        if (height == null && weight == null) return;

        java.time.LocalDate today = java.time.LocalDate.now(BUSINESS_ZONE);
        List<GrowthRecord> records = growthRecordRepository.findByHealthProfileIdOrderByRecordDateDesc(profile.getId());

        GrowthRecord record = null;
        // Check if there is already a record for today
        for (GrowthRecord r : records) {
            if (r.getRecordDate().equals(today)) {
                record = r;
                break;
            }
        }

        if (record == null) {
            // Find latest values to fill missing fields if only one is updated
            java.math.BigDecimal lastHeight = height;
            java.math.BigDecimal lastWeight = weight;
            if (!records.isEmpty()) {
                GrowthRecord latest = records.get(0);
                if (lastHeight == null) lastHeight = latest.getHeightCm();
                if (lastWeight == null) lastWeight = latest.getWeightKg();
            }

            java.math.BigDecimal bmi = null;
            if (lastHeight != null && lastWeight != null
                    && lastHeight.compareTo(java.math.BigDecimal.ZERO) > 0) {
                java.math.BigDecimal heightM = lastHeight.divide(new java.math.BigDecimal("100"), 4, java.math.RoundingMode.HALF_UP);
                bmi = lastWeight.divide(heightM.multiply(heightM), 1, java.math.RoundingMode.HALF_UP);
            }

            record = GrowthRecord.builder()
                    .healthProfile(profile)
                    .recordDate(today)
                    .heightCm(lastHeight)
                    .weightKg(lastWeight)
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
            }
        }

        growthRecordRepository.save(record);
    }

    private void validateDateOfBirth(java.time.LocalDate dateOfBirth) {
        if (dateOfBirth != null && dateOfBirth.isAfter(java.time.LocalDate.now(BUSINESS_ZONE))) {
            throw new BadRequestException("Date of birth cannot be in the future");
        }
    }
}
