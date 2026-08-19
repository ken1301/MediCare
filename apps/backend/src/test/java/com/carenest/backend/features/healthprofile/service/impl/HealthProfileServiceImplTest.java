package com.carenest.backend.features.healthprofile.service.impl;

import com.carenest.backend.core.exception.BadRequestException;
import com.carenest.backend.core.exception.DuplicateResourceException;
import com.carenest.backend.core.exception.ResourceNotFoundException;
import com.carenest.backend.features.auth.entity.User;
import com.carenest.backend.features.auth.enums.Gender;
import com.carenest.backend.features.auth.repository.UserRepository;
import com.carenest.backend.features.family.context.FamilyRequestContext;
import com.carenest.backend.features.family.entity.Family;
import com.carenest.backend.features.family.entity.FamilyMember;
import com.carenest.backend.features.family.enums.FamilyRole;
import com.carenest.backend.features.family.repository.FamilyRepository;
import com.carenest.backend.features.family.repository.FamilyMemberRepository;
import com.carenest.backend.features.family.util.FamilySecurityUtil;
import com.carenest.backend.features.growth.repository.GrowthRecordRepository;
import com.carenest.backend.features.healthprofile.dto.request.HealthProfileCreateRequest;
import com.carenest.backend.features.healthprofile.dto.request.HealthProfileUpdateRequest;
import com.carenest.backend.features.healthprofile.dto.response.HealthProfileResponse;
import com.carenest.backend.features.healthprofile.entity.HealthProfile;
import com.carenest.backend.features.healthprofile.mapper.HealthProfileMapper;
import com.carenest.backend.features.healthprofile.repository.HealthProfileRepository;
import com.carenest.backend.features.healthprofile.repository.ProfilePrivacyGrantRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.Instant;
import java.time.ZoneId;
import java.util.TimeZone;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentCaptor.forClass;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HealthProfileServiceImplTest {

    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    @Mock private HealthProfileRepository healthProfileRepository;
    @Mock private UserRepository userRepository;
    @Mock private FamilyRepository familyRepository;
    @Mock private FamilyMemberRepository familyMemberRepository;
    @Mock private HealthProfileMapper healthProfileMapper;
    @Mock private GrowthRecordRepository growthRecordRepository;
    @Mock private FamilySecurityUtil familySecurityUtil;
    @Mock private ProfilePrivacyGrantRepository profilePrivacyGrantRepository;

    @InjectMocks
    private HealthProfileServiceImpl healthProfileService;

    private User user;
    private Family family;

    @BeforeEach
    void setUp() {
        user = User.builder()
                .email("parent@example.com")
                .fullName("Parent")
                .passwordHash("hash")
                .gender(Gender.OTHER)
                .dateOfBirth(LocalDate.of(1995, 1, 1))
                .build();
        user.setId(1L);

        family = Family.builder()
                .name("Family One")
                .owner(user)
                .build();
        family.setId(10L);
    }

    @AfterEach
    void tearDown() {
        FamilyRequestContext.clear();
    }

    @Test
    void createHealthProfile_rejectsDuplicateProfileInSameFamily() {
        HealthProfileCreateRequest request = HealthProfileCreateRequest.builder()
                .familyId(10L)
                .fullName("Kid")
                .dateOfBirth(LocalDate.of(2020, 1, 1))
                .gender(Gender.OTHER)
                .relationship("Child")
                .build();

        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        doNothing().when(familySecurityUtil).checkUserBelongsToFamily(10L);
        when(familyRepository.findById(10L)).thenReturn(Optional.of(family));
        when(healthProfileRepository.existsByUserIdAndFamilyIdAndDeletedAtIsNull(1L, 10L)).thenReturn(true);

        assertThrows(DuplicateResourceException.class, () -> healthProfileService.createHealthProfile(1L, request));
    }

    @Test
    void createHealthProfile_rejectsFutureDateOfBirthBeforeFamilyLookup() {
        HealthProfileCreateRequest request = HealthProfileCreateRequest.builder()
                .fullName("Future")
                .dateOfBirth(Instant.now().atZone(BUSINESS_ZONE).toLocalDate().plusDays(1))
                .gender(Gender.OTHER)
                .build();

        when(userRepository.findById(1L)).thenReturn(Optional.of(user));

        assertThrows(BadRequestException.class, () -> healthProfileService.createHealthProfile(1L, request));
        verify(familyRepository, never()).findById(org.mockito.ArgumentMatchers.any());
        verify(healthProfileRepository, never()).save(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void createHealthProfile_rejectsGenericDependentCreation() {
        HealthProfileCreateRequest request = HealthProfileCreateRequest.builder()
                .fullName("Kid")
                .dateOfBirth(LocalDate.of(2020, 1, 1))
                .gender(Gender.OTHER)
                .isChild(true)
                .build();

        when(userRepository.findById(1L)).thenReturn(Optional.of(user));

        assertThrows(BadRequestException.class, () -> healthProfileService.createHealthProfile(1L, request));
        verify(familyRepository, never()).findById(org.mockito.ArgumentMatchers.any());
        verify(healthProfileRepository, never()).save(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void createHealthProfile_mapsConcurrentPersonalProfileInsertToConflict() {
        HealthProfileCreateRequest request = HealthProfileCreateRequest.builder()
                .fullName("Parent")
                .dateOfBirth(LocalDate.of(1995, 1, 1))
                .gender(Gender.OTHER)
                .build();

        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        doThrow(new org.springframework.dao.DataIntegrityViolationException("unique personal profile"))
                .when(healthProfileRepository).save(org.mockito.ArgumentMatchers.any(HealthProfile.class));

        assertThrows(DuplicateResourceException.class, () -> healthProfileService.createHealthProfile(1L, request));
    }

    @Test
    void updateHealthProfile_rejectsFutureDateOfBirthBeforeProfileLookup() {
        HealthProfileUpdateRequest request = HealthProfileUpdateRequest.builder()
                .fullName("Future")
                .dateOfBirth(Instant.now().atZone(BUSINESS_ZONE).toLocalDate().plusDays(1))
                .gender(Gender.OTHER)
                .build();

        doNothing().when(familySecurityUtil).checkCanWriteHealthProfile(100L);

        assertThrows(BadRequestException.class, () -> healthProfileService.updateHealthProfile(100L, request));
        verify(healthProfileRepository, never()).findByIdAndDeletedAtIsNull(100L);
        verify(healthProfileRepository, never()).save(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void createDependentProfile_rejectsRegularMember() {
        com.carenest.backend.features.healthprofile.dto.request.CreateDependentRequest request =
                dependentRequest();
        FamilyMember member = FamilyMember.builder()
                .family(family)
                .user(user)
                .role(FamilyRole.MEMBER)
                .build();

        doNothing().when(familySecurityUtil).checkUserBelongsToFamily(10L);
        when(familyMemberRepository.findByFamilyIdAndUserId(10L, 1L)).thenReturn(java.util.Optional.of(member));

        assertThrows(org.springframework.security.access.AccessDeniedException.class,
                () -> healthProfileService.createDependentProfile(1L, request));
        verify(healthProfileRepository, never()).save(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void createDependentProfile_allowsFamilyOwner() {
        com.carenest.backend.features.healthprofile.dto.request.CreateDependentRequest request =
                dependentRequest();
        FamilyMember owner = FamilyMember.builder()
                .family(family)
                .user(user)
                .role(FamilyRole.OWNER)
                .build();
        HealthProfile saved = HealthProfile.builder()
                .family(family)
                .fullName("Kid")
                .dateOfBirth(LocalDate.of(2020, 1, 1))
                .gender(Gender.OTHER)
                .isChild(true)
                .build();

        doNothing().when(familySecurityUtil).checkUserBelongsToFamily(10L);
        when(familyMemberRepository.findByFamilyIdAndUserId(10L, 1L)).thenReturn(java.util.Optional.of(owner));
        when(familyRepository.findById(10L)).thenReturn(java.util.Optional.of(family));
        when(healthProfileRepository.save(org.mockito.ArgumentMatchers.any())).thenReturn(saved);

        healthProfileService.createDependentProfile(1L, request);

        verify(healthProfileRepository).save(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void createDependentProfile_rejectsFutureDateOfBirthUsingBusinessDate() {
        com.carenest.backend.features.healthprofile.dto.request.CreateDependentRequest request =
                dependentRequest();
        request.setDateOfBirth(Instant.now().atZone(BUSINESS_ZONE).toLocalDate().plusDays(1));
        FamilyMember owner = FamilyMember.builder()
                .family(family)
                .user(user)
                .role(FamilyRole.OWNER)
                .build();

        doNothing().when(familySecurityUtil).checkUserBelongsToFamily(10L);
        when(familyMemberRepository.findByFamilyIdAndUserId(10L, 1L)).thenReturn(java.util.Optional.of(owner));

        assertThrows(BadRequestException.class,
                () -> healthProfileService.createDependentProfile(1L, request));
        verify(familyRepository, never()).findById(10L);
        verify(healthProfileRepository, never()).save(org.mockito.ArgumentMatchers.any());
    }

    private com.carenest.backend.features.healthprofile.dto.request.CreateDependentRequest dependentRequest() {
        return com.carenest.backend.features.healthprofile.dto.request.CreateDependentRequest.builder()
                .familyId(10L)
                .fullName("Kid")
                .dateOfBirth(LocalDate.of(2020, 1, 1))
                .gender(Gender.OTHER)
                .relationship("Child")
                .build();
    }

    @Test
    void getMyHealthProfile_throwsWhenNoProfileExists() {
        when(healthProfileRepository.findFirstByUserIdAndFamilyIsNullAndIsChildFalseAndDeletedAtIsNull(1L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> healthProfileService.getMyHealthProfile(1L));
    }

    @Test
    void getMyHealthProfile_returnsPersonalProfile() {
        HealthProfile profile = HealthProfile.builder()
                .user(user)
                .fullName("Personal Profile")
                .dateOfBirth(LocalDate.of(1995, 1, 1))
                .gender(Gender.OTHER)
                .build();
        profile.setId(100L);

        HealthProfileResponse mapped = new HealthProfileResponse();
        mapped.setId(100L);
        mapped.setFullName("Personal Profile");

        when(healthProfileRepository.findFirstByUserIdAndFamilyIsNullAndIsChildFalseAndDeletedAtIsNull(1L)).thenReturn(Optional.of(profile));
        when(healthProfileMapper.toResponse(profile)).thenReturn(mapped);
        when(growthRecordRepository.findByHealthProfileIdOrderByRecordDateDesc(100L)).thenReturn(List.of());

        HealthProfileResponse response = healthProfileService.getMyHealthProfile(1L);

        assertEquals(100L, response.getId());
        assertEquals("Personal Profile", response.getFullName());
    }

    @Test
    void updateHealthProfileUsesVietnamBusinessDateWhenJvmIsUtc() {
        HealthProfile profile = HealthProfile.builder()
                .fullName("Parent")
                .dateOfBirth(LocalDate.of(1995, 1, 1))
                .gender(Gender.OTHER)
                .build();
        profile.setId(100L);
        HealthProfileResponse mapped = new HealthProfileResponse();
        mapped.setId(100L);
        HealthProfileUpdateRequest request = HealthProfileUpdateRequest.builder()
                .fullName("Parent updated")
                .dateOfBirth(profile.getDateOfBirth())
                .gender(Gender.OTHER)
                .height(new java.math.BigDecimal("170.0"))
                .weight(new java.math.BigDecimal("65.0"))
                .build();
        LocalDate expectedDate = Instant.now().atZone(BUSINESS_ZONE).toLocalDate();

        when(healthProfileRepository.findByIdForUpdateAndDeletedAtIsNull(100L)).thenReturn(Optional.of(profile));
        when(healthProfileRepository.save(profile)).thenReturn(profile);
        when(healthProfileMapper.toResponse(profile)).thenReturn(mapped);
        when(growthRecordRepository.findByHealthProfileIdOrderByRecordDateDesc(100L)).thenReturn(List.of());

        TimeZone originalTimeZone = TimeZone.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
            healthProfileService.updateHealthProfile(100L, request);
        } finally {
            TimeZone.setDefault(originalTimeZone);
        }

        org.mockito.ArgumentCaptor<com.carenest.backend.features.growth.entity.GrowthRecord> captor =
                forClass(com.carenest.backend.features.growth.entity.GrowthRecord.class);
        verify(growthRecordRepository).save(captor.capture());
        assertEquals(expectedDate, captor.getValue().getRecordDate());
    }

    @Test
    void updateHealthProfile_preservesDependentFlagWhenRequestAttemptsToChangeIt() {
        HealthProfile profile = HealthProfile.builder()
                .fullName("Kid")
                .dateOfBirth(LocalDate.of(2020, 1, 1))
                .gender(Gender.OTHER)
                .isChild(true)
                .build();
        profile.setId(101L);
        HealthProfileResponse mapped = new HealthProfileResponse();
        mapped.setId(101L);
        HealthProfileUpdateRequest request = HealthProfileUpdateRequest.builder()
                .fullName("Kid updated")
                .dateOfBirth(profile.getDateOfBirth())
                .gender(Gender.OTHER)
                .isChild(false)
                .build();

        when(healthProfileRepository.findByIdForUpdateAndDeletedAtIsNull(101L)).thenReturn(Optional.of(profile));
        when(healthProfileRepository.save(profile)).thenReturn(profile);
        when(healthProfileMapper.toResponse(profile)).thenReturn(mapped);
        when(growthRecordRepository.findByHealthProfileIdOrderByRecordDateDesc(101L)).thenReturn(List.of());

        healthProfileService.updateHealthProfile(101L, request);

        assertTrue(profile.getIsChild());
    }

    @Test
    void updateHealthProfile_doesNotInventMissingMeasurement() {
        HealthProfile profile = HealthProfile.builder()
                .fullName("Parent")
                .dateOfBirth(LocalDate.of(1995, 1, 1))
                .gender(Gender.OTHER)
                .build();
        profile.setId(102L);
        HealthProfileResponse mapped = new HealthProfileResponse();
        mapped.setId(102L);
        HealthProfileUpdateRequest request = HealthProfileUpdateRequest.builder()
                .fullName("Parent")
                .dateOfBirth(profile.getDateOfBirth())
                .gender(Gender.OTHER)
                .height(new java.math.BigDecimal("170.0"))
                .weight(null)
                .build();

        when(healthProfileRepository.findByIdForUpdateAndDeletedAtIsNull(102L)).thenReturn(Optional.of(profile));
        when(healthProfileRepository.save(profile)).thenReturn(profile);
        when(healthProfileMapper.toResponse(profile)).thenReturn(mapped);
        when(growthRecordRepository.findByHealthProfileIdOrderByRecordDateDesc(102L)).thenReturn(List.of());

        healthProfileService.updateHealthProfile(102L, request);

        org.mockito.ArgumentCaptor<com.carenest.backend.features.growth.entity.GrowthRecord> captor =
                forClass(com.carenest.backend.features.growth.entity.GrowthRecord.class);
        verify(growthRecordRepository).save(captor.capture());
        assertEquals(new java.math.BigDecimal("170.0"), captor.getValue().getHeightCm());
        assertNull(captor.getValue().getWeightKg());
        assertNull(captor.getValue().getBmi());
    }

    @Test
    void deleteHealthProfile_softDeletesAndRevokesActivePrivacyGrants() {
        HealthProfile profile = HealthProfile.builder()
                .user(user)
                .fullName("Parent")
                .dateOfBirth(LocalDate.of(1995, 1, 1))
                .gender(Gender.OTHER)
                .build();
        profile.setId(103L);

        doNothing().when(familySecurityUtil).checkCanWriteHealthProfile(103L);
        when(healthProfileRepository.findByIdForUpdateAndDeletedAtIsNull(103L)).thenReturn(Optional.of(profile));

        healthProfileService.deleteHealthProfile(103L);

        verify(profilePrivacyGrantRepository).revokeActiveGrantsForProfile(org.mockito.ArgumentMatchers.eq(103L), org.mockito.ArgumentMatchers.any());
        verify(healthProfileRepository).save(profile);
        assertTrue(profile.getDeletedAt() != null);
    }
}
