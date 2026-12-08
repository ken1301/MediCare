package com.medicare.backend.features.healthprofile.service.impl;

import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.core.exception.DuplicateResourceException;
import com.medicare.backend.core.exception.ResourceNotFoundException;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.Gender;
import com.medicare.backend.features.auth.repository.UserRepository;
import com.medicare.backend.features.family.context.FamilyRequestContext;
import com.medicare.backend.features.family.entity.Family;
import com.medicare.backend.features.family.entity.FamilyMember;
import com.medicare.backend.features.family.enums.FamilyRole;
import com.medicare.backend.features.family.repository.FamilyRepository;
import com.medicare.backend.features.family.repository.FamilyMemberRepository;
import com.medicare.backend.features.family.util.FamilySecurityUtil;
import com.medicare.backend.features.growth.entity.GrowthRecord;
import com.medicare.backend.features.growth.repository.GrowthRecordRepository;
import com.medicare.backend.features.healthprofile.dto.request.HealthProfileCreateRequest;
import com.medicare.backend.features.healthprofile.dto.request.HealthProfileUpdateRequest;
import com.medicare.backend.features.healthprofile.dto.request.HealthProfileFullUpdateRequest;
import com.medicare.backend.features.healthprofile.dto.request.MedicalInfoUpdateRequest;
import com.medicare.backend.features.healthprofile.dto.response.HealthProfileResponse;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import com.medicare.backend.features.healthprofile.mapper.HealthProfileMapper;
import com.medicare.backend.features.healthprofile.repository.HealthProfileRepository;
import com.medicare.backend.features.healthprofile.repository.ProfilePrivacyGrantRepository;
import com.medicare.backend.features.appointment.entity.Appointment;
import com.medicare.backend.features.appointment.enums.AppointmentStatus;
import com.medicare.backend.features.appointment.repository.AppointmentRepository;
import com.medicare.backend.features.booking.entity.BookingRequest;
import com.medicare.backend.features.booking.enums.BookingRequestType;
import com.medicare.backend.features.booking.enums.BookingStatus;
import com.medicare.backend.features.booking.repository.BookingRequestRepository;
import com.medicare.backend.features.medication.entity.Medication;
import com.medicare.backend.features.medication.enums.MedicationFrequency;
import com.medicare.backend.features.medication.enums.MedicationStatus;
import com.medicare.backend.features.medication.repository.MedicationRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;

import java.time.LocalDate;
import java.time.Instant;
import java.time.ZoneId;
import java.util.TimeZone;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentCaptor.forClass;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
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
    @Mock private AppointmentRepository appointmentRepository;
    @Mock private BookingRequestRepository bookingRequestRepository;
    @Mock private MedicationRepository medicationRepository;
    @Mock private CacheManager cacheManager;
    @Mock private Cache dashboardCache;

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

        when(userRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(user));
        doNothing().when(familySecurityUtil).checkUserBelongsToFamily(10L);
        when(familyRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(family));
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

        when(userRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(user));

        assertThrows(BadRequestException.class, () -> healthProfileService.createHealthProfile(1L, request));
        verify(familyRepository, never()).findById(org.mockito.ArgumentMatchers.any());
        verify(healthProfileRepository, never()).save(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void updatePayloads_rejectNullBeforeSecurityOrPersistence() {
        assertThrows(BadRequestException.class,
                () -> healthProfileService.updateHealthProfile(100L, null));
        assertThrows(BadRequestException.class,
                () -> healthProfileService.updateFullHealthProfile(100L, null));
        assertThrows(BadRequestException.class,
                () -> healthProfileService.updateMedicalInfo(100L, null));

        verifyNoInteractions(familySecurityUtil, healthProfileRepository, healthProfileMapper,
                growthRecordRepository, profilePrivacyGrantRepository, appointmentRepository,
                bookingRequestRepository, medicationRepository, cacheManager);
    }
    @Test
    void createHealthProfile_rejectsGenericDependentCreation() {
        HealthProfileCreateRequest request = HealthProfileCreateRequest.builder()
                .fullName("Kid")
                .dateOfBirth(LocalDate.of(2020, 1, 1))
                .gender(Gender.OTHER)
                .isChild(true)
                .build();

        when(userRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(user));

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

        when(userRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(user));
        doThrow(new org.springframework.dao.DataIntegrityViolationException("unique personal profile"))
                .when(healthProfileRepository).save(org.mockito.ArgumentMatchers.any(HealthProfile.class));

        assertThrows(DuplicateResourceException.class, () -> healthProfileService.createHealthProfile(1L, request));
    }

    @Test
    void updateHealthProfile_copiesPersonalDetailsToTheAccount() {
        user.setDateOfBirth(null);
        HealthProfile profile = HealthProfile.builder().user(user).fullName("Parent").isChild(false).build();
        profile.setId(120L);
        HealthProfileUpdateRequest request = HealthProfileUpdateRequest.builder()
                .fullName("Parent New")
                .dateOfBirth(LocalDate.of(1990, 5, 6))
                .gender(Gender.FEMALE)
                .build();
        doNothing().when(familySecurityUtil).checkCanWriteHealthProfile(120L);
        when(healthProfileRepository.findByIdForUpdateAndDeletedAtIsNull(120L)).thenReturn(Optional.of(profile));
        when(healthProfileRepository.save(profile)).thenReturn(profile);
        when(healthProfileMapper.toResponse(profile)).thenReturn(new HealthProfileResponse());

        healthProfileService.updateHealthProfile(120L, request);

        assertEquals("Parent New", user.getFullName());
        assertEquals(LocalDate.of(1990, 5, 6), user.getDateOfBirth());
        assertEquals(Gender.FEMALE, user.getGender());
        verify(userRepository).save(user);
    }

    @Test
    void updateHealthProfile_leavesTheAccountAloneForFamilyProfiles() {
        HealthProfile profile = HealthProfile.builder().user(user).family(family).fullName("Parent").isChild(false).build();
        profile.setId(121L);
        HealthProfileUpdateRequest request = HealthProfileUpdateRequest.builder()
                .fullName("Parent In Family")
                .dateOfBirth(LocalDate.of(1990, 5, 6))
                .gender(Gender.FEMALE)
                .build();
        doNothing().when(familySecurityUtil).checkCanWriteHealthProfile(121L);
        when(healthProfileRepository.findByIdForUpdateAndDeletedAtIsNull(121L)).thenReturn(Optional.of(profile));
        when(healthProfileRepository.save(profile)).thenReturn(profile);
        when(healthProfileMapper.toResponse(profile)).thenReturn(new HealthProfileResponse());

        healthProfileService.updateHealthProfile(121L, request);

        assertEquals("Parent", user.getFullName());
        assertEquals(LocalDate.of(1995, 1, 1), user.getDateOfBirth());
        verify(userRepository, never()).save(any());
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
    void createDependentProfile_rejectsNonPositiveUserIdBeforeRepositoryOrSecurityLookup() {
        com.medicare.backend.features.healthprofile.dto.request.CreateDependentRequest request = dependentRequest();

        assertThrows(BadRequestException.class,
                () -> healthProfileService.createDependentProfile(0L, request));

        verify(familyRepository, never()).findByIdForUpdate(any());
        verify(familySecurityUtil, never()).checkUserBelongsToFamily(any());
        verify(familyMemberRepository, never()).findByFamilyIdAndUserId(any(), any());
        verify(healthProfileRepository, never()).save(any());
    }

    @Test
    void createHealthProfile_rejectsNonPositiveUserIdBeforeRepositoryLookup() {
        HealthProfileCreateRequest request = HealthProfileCreateRequest.builder()
                .fullName("Parent")
                .dateOfBirth(LocalDate.of(1995, 1, 1))
                .gender(Gender.OTHER)
                .build();

        assertThrows(BadRequestException.class,
                () -> healthProfileService.createHealthProfile(0L, request));

        verify(userRepository, never()).findByIdForUpdate(any());
        verify(healthProfileRepository, never()).save(any());
    }

    @Test
    void createHealthProfile_rejectsNullRequestBeforeUserLookup() {
        assertThrows(BadRequestException.class,
                () -> healthProfileService.createHealthProfile(1L, null));

        verifyNoInteractions(userRepository, familyRepository, healthProfileRepository);
    }

    @Test
    void profileAndFamilyIds_failClosedBeforeAuthorizationOrRepositoryAccess() {
        HealthProfileCreateRequest invalidFamily = HealthProfileCreateRequest.builder()
                .familyId(0L)
                .fullName("Profile")
                .dateOfBirth(LocalDate.now(BUSINESS_ZONE))
                .gender(Gender.MALE)
                .build();
        HealthProfileUpdateRequest update = HealthProfileUpdateRequest.builder()
                .fullName("Profile")
                .dateOfBirth(LocalDate.now(BUSINESS_ZONE))
                .gender(Gender.MALE)
                .build();

        assertThrows(BadRequestException.class, () -> healthProfileService.createHealthProfile(1L, invalidFamily));
        assertThrows(BadRequestException.class, () -> healthProfileService.getFamilyHealthProfiles(0L));
        assertThrows(BadRequestException.class, () -> healthProfileService.getFamilyHealthProfilesPage(0L, PageRequest.of(0, 10)));
        assertThrows(BadRequestException.class, () -> healthProfileService.getHealthProfileById(0L));
        assertThrows(BadRequestException.class, () -> healthProfileService.updateHealthProfile(0L, update));
        assertThrows(BadRequestException.class, () -> healthProfileService.updateFullHealthProfile(0L, null));
        assertThrows(BadRequestException.class, () -> healthProfileService.deleteHealthProfile(0L));
        assertThrows(BadRequestException.class, () -> healthProfileService.updateMedicalInfo(0L, new MedicalInfoUpdateRequest()));

        verifyNoInteractions(
                userRepository,
                familyRepository,
                familySecurityUtil,
                healthProfileRepository,
                familyMemberRepository,
                profilePrivacyGrantRepository
        );
    }

    @Test
    void profileTextLimits_failClosedBeforeAuthorizationOrPersistence() {
        HealthProfileCreateRequest oversizedName = HealthProfileCreateRequest.builder()
                .fullName("x".repeat(101))
                .dateOfBirth(LocalDate.now(BUSINESS_ZONE))
                .gender(Gender.MALE)
                .build();
        HealthProfileFullUpdateRequest oversizedAvatar = HealthProfileFullUpdateRequest.builder()
                .fullName("Profile")
                .dateOfBirth(LocalDate.now(BUSINESS_ZONE))
                .gender(Gender.MALE)
                .avatarUrl("x".repeat(501))
                .build();
        MedicalInfoUpdateRequest oversizedPhone = new MedicalInfoUpdateRequest();
        oversizedPhone.setEmergencyContactPhone("1".repeat(21));
        com.medicare.backend.features.healthprofile.dto.request.CreateDependentRequest oversizedRelationship =
                dependentRequest();
        oversizedRelationship.setRelationship("x".repeat(51));

        assertThrows(BadRequestException.class, () -> healthProfileService.createHealthProfile(1L, oversizedName));
        assertThrows(BadRequestException.class, () -> healthProfileService.updateFullHealthProfile(100L, oversizedAvatar));
        assertThrows(BadRequestException.class, () -> healthProfileService.updateMedicalInfo(100L, oversizedPhone));
        assertThrows(BadRequestException.class, () -> healthProfileService.createDependentProfile(1L, oversizedRelationship));

        verifyNoInteractions(
                userRepository,
                familyRepository,
                familySecurityUtil,
                healthProfileRepository,
                familyMemberRepository,
                profilePrivacyGrantRepository
        );
    }

    @Test
    void getMyHealthProfile_rejectsNonPositiveUserIdBeforeRepositoryLookup() {
        assertThrows(BadRequestException.class,
                () -> healthProfileService.getMyHealthProfile(0L));

        verify(healthProfileRepository, never())
                .findFirstByUserIdAndFamilyIsNullAndIsChildFalseAndDeletedAtIsNull(any());
    }

    @Test
    void createDependentProfile_rejectsNonPositiveFamilyIdBeforeRepositoryOrSecurityLookup() {
        com.medicare.backend.features.healthprofile.dto.request.CreateDependentRequest request = dependentRequest();
        request.setFamilyId(0L);

        assertThrows(BadRequestException.class,
                () -> healthProfileService.createDependentProfile(1L, request));

        verify(familyRepository, never()).findByIdForUpdate(any());
        verify(familySecurityUtil, never()).checkUserBelongsToFamily(any());
        verify(familyMemberRepository, never()).findByFamilyIdAndUserId(any(), any());
        verify(healthProfileRepository, never()).save(any());
    }

    @Test
    void createDependentProfile_rejectsRegularMember() {
        com.medicare.backend.features.healthprofile.dto.request.CreateDependentRequest request =
                dependentRequest();
        FamilyMember member = FamilyMember.builder()
                .family(family)
                .user(user)
                .role(FamilyRole.MEMBER)
                .build();

        when(familyRepository.findByIdForUpdate(10L)).thenReturn(java.util.Optional.of(family));
        doNothing().when(familySecurityUtil).checkUserBelongsToFamily(10L);
        when(familyMemberRepository.findByFamilyIdAndUserId(10L, 1L)).thenReturn(java.util.Optional.of(member));

        assertThrows(org.springframework.security.access.AccessDeniedException.class,
                () -> healthProfileService.createDependentProfile(1L, request));
        verify(healthProfileRepository, never()).save(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void createDependentProfile_allowsFamilyOwner() {
        com.medicare.backend.features.healthprofile.dto.request.CreateDependentRequest request =
                dependentRequest();
        request.setFullName("  Kid  ");
        request.setRelationship("  Child  ");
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
        when(familyRepository.findByIdForUpdate(10L)).thenReturn(java.util.Optional.of(family));
        when(healthProfileRepository.save(org.mockito.ArgumentMatchers.any())).thenReturn(saved);

        healthProfileService.createDependentProfile(1L, request);

        ArgumentCaptor<HealthProfile> profileCaptor = forClass(HealthProfile.class);
        verify(healthProfileRepository).save(profileCaptor.capture());
        assertEquals("Kid", profileCaptor.getValue().getFullName());
        assertEquals("Child", profileCaptor.getValue().getRelationship());
    }

    @Test
    void createDependentProfile_rejectsFutureDateOfBirthUsingBusinessDate() {
        com.medicare.backend.features.healthprofile.dto.request.CreateDependentRequest request =
                dependentRequest();
        request.setDateOfBirth(Instant.now().atZone(BUSINESS_ZONE).toLocalDate().plusDays(1));
        FamilyMember owner = FamilyMember.builder()
                .family(family)
                .user(user)
                .role(FamilyRole.OWNER)
                .build();

        when(familyRepository.findByIdForUpdate(10L)).thenReturn(java.util.Optional.of(family));
        doNothing().when(familySecurityUtil).checkUserBelongsToFamily(10L);
        when(familyMemberRepository.findByFamilyIdAndUserId(10L, 1L)).thenReturn(java.util.Optional.of(owner));

        assertThrows(BadRequestException.class,
                () -> healthProfileService.createDependentProfile(1L, request));
        verify(familyRepository).findByIdForUpdate(10L);
        verify(healthProfileRepository, never()).save(org.mockito.ArgumentMatchers.any());
    }

    private com.medicare.backend.features.healthprofile.dto.request.CreateDependentRequest dependentRequest() {
        return com.medicare.backend.features.healthprofile.dto.request.CreateDependentRequest.builder()
                .familyId(10L)
                .fullName("Kid")
                .dateOfBirth(LocalDate.of(2020, 1, 1))
                .gender(Gender.OTHER)
                .relationship("Child")
                .build();
    }

    @Test
    void updateFullHealthProfile_updatesDetailsAndMedicalInfoInSingleTransaction() {
        HealthProfile profile = HealthProfile.builder()
                .fullName("Old name")
                .dateOfBirth(LocalDate.of(1995, 1, 1))
                .gender(Gender.OTHER)
                .isChild(true)
                .build();
        profile.setId(106L);
        HealthProfileResponse mapped = HealthProfileResponse.builder().id(106L).build();

        HealthProfileFullUpdateRequest request = HealthProfileFullUpdateRequest.builder()
                .fullName("  Updated name  ")
                .dateOfBirth(LocalDate.of(1994, 2, 3))
                .gender(Gender.FEMALE)
                .relationship("  Parent  ")
                .notes("  Updated notes  ")
                .avatarUrl("  https://example.test/avatar.png  ")
                .height(new java.math.BigDecimal("170.0"))
                .weight(new java.math.BigDecimal("65.0"))
                .bloodType(com.medicare.backend.features.healthprofile.enums.BloodType.A_POSITIVE)
                .allergies("  Pollen  ")
                .chronicDiseases("  Asthma  ")
                .emergencyContactName("  Emergency contact  ")
                .emergencyContactPhone("  +84123456789  ")
                .build();

        doNothing().when(familySecurityUtil).checkCanWriteHealthProfile(106L);
        when(healthProfileRepository.findByIdForUpdateAndDeletedAtIsNull(106L)).thenReturn(Optional.of(profile));
        when(healthProfileRepository.save(profile)).thenReturn(profile);
        when(healthProfileMapper.toResponse(profile)).thenReturn(mapped);
        when(growthRecordRepository.findByHealthProfileIdAndRecordDate(eq(106L), any(LocalDate.class)))
                .thenReturn(Optional.empty());

        HealthProfileResponse response = healthProfileService.updateFullHealthProfile(106L, request);

        assertEquals(106L, response.getId());
        assertEquals("Updated name", profile.getFullName());
        assertEquals(LocalDate.of(1994, 2, 3), profile.getDateOfBirth());
        assertEquals(Gender.FEMALE, profile.getGender());
        assertEquals("Parent", profile.getRelationship());
        assertEquals("Updated notes", profile.getNotes());
        assertEquals("https://example.test/avatar.png", profile.getAvatarUrl());
        assertEquals(com.medicare.backend.features.healthprofile.enums.BloodType.A_POSITIVE, profile.getBloodType());
        assertEquals("Pollen", profile.getAllergies());
        assertEquals("Asthma", profile.getChronicDiseases());
        assertEquals("Emergency contact", profile.getEmergencyContactName());
        assertEquals("+84123456789", profile.getEmergencyContactPhone());
        assertTrue(profile.getIsChild());
        verify(healthProfileRepository, times(1)).save(profile);
        verify(growthRecordRepository, times(1)).save(any());
    }

    @Test
    void updateFullHealthProfile_isAnnotatedWithTransactionalBoundary() throws NoSuchMethodException {
        java.lang.reflect.Method method = HealthProfileServiceImpl.class.getMethod(
                "updateFullHealthProfile", Long.class, HealthProfileFullUpdateRequest.class);
        assertNotNull(method.getAnnotation(org.springframework.transaction.annotation.Transactional.class));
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

        TimeZone originalTimeZone = TimeZone.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
            healthProfileService.updateHealthProfile(100L, request);
        } finally {
            TimeZone.setDefault(originalTimeZone);
        }

        org.mockito.ArgumentCaptor<com.medicare.backend.features.growth.entity.GrowthRecord> captor =
                forClass(com.medicare.backend.features.growth.entity.GrowthRecord.class);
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

        healthProfileService.updateHealthProfile(102L, request);

        org.mockito.ArgumentCaptor<com.medicare.backend.features.growth.entity.GrowthRecord> captor =
                forClass(com.medicare.backend.features.growth.entity.GrowthRecord.class);
        verify(growthRecordRepository).save(captor.capture());
        assertEquals(new java.math.BigDecimal("170.0"), captor.getValue().getHeightCm());
        assertNull(captor.getValue().getWeightKg());
        assertNull(captor.getValue().getBmi());
    }

    @Test
    void updateHealthProfile_partialUpdateOnNewDay_noHistoricalImputationOrCrossDateBmi() {
        HealthProfile profile = HealthProfile.builder()
                .fullName("Adult")
                .dateOfBirth(LocalDate.of(1990, 1, 1))
                .gender(Gender.OTHER)
                .build();
        profile.setId(201L);

        HealthProfileResponse mapped = new HealthProfileResponse();
        mapped.setId(201L);

        HealthProfileUpdateRequest request = HealthProfileUpdateRequest.builder()
                .fullName("Adult")
                .dateOfBirth(profile.getDateOfBirth())
                .gender(Gender.OTHER)
                .height(new java.math.BigDecimal("175.0"))
                .weight(null)
                .build();

        LocalDate today = LocalDate.now(BUSINESS_ZONE);

        when(healthProfileRepository.findByIdForUpdateAndDeletedAtIsNull(201L)).thenReturn(Optional.of(profile));
        when(healthProfileRepository.save(profile)).thenReturn(profile);
        when(healthProfileMapper.toResponse(profile)).thenReturn(mapped);
        when(growthRecordRepository.findByHealthProfileIdAndRecordDate(201L, today)).thenReturn(Optional.empty());

        healthProfileService.updateHealthProfile(201L, request);

        org.mockito.ArgumentCaptor<com.medicare.backend.features.growth.entity.GrowthRecord> captor =
                forClass(com.medicare.backend.features.growth.entity.GrowthRecord.class);
        verify(growthRecordRepository).save(captor.capture());
        com.medicare.backend.features.growth.entity.GrowthRecord saved = captor.getValue();
        assertEquals(new java.math.BigDecimal("175.0"), saved.getHeightCm());
        assertNull(saved.getWeightKg());
        assertNull(saved.getBmi());
        assertEquals(today, saved.getRecordDate());
        verify(growthRecordRepository, never()).findByHealthProfileIdOrderByRecordDateDescIdDesc(org.mockito.ArgumentMatchers.anyLong());
    }

    @Test
    void updateHealthProfile_sameDayPatch_computesBmiWhenBothFieldsOnSameRecord() {
        HealthProfile profile = HealthProfile.builder()
                .fullName("Adult")
                .dateOfBirth(LocalDate.of(1990, 1, 1))
                .gender(Gender.OTHER)
                .build();
        profile.setId(202L);

        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        com.medicare.backend.features.growth.entity.GrowthRecord existingTodayRecord =
                com.medicare.backend.features.growth.entity.GrowthRecord.builder()
                        .healthProfile(profile)
                        .recordDate(today)
                        .heightCm(new java.math.BigDecimal("160.0"))
                        .weightKg(null)
                        .bmi(null)
                        .build();

        HealthProfileResponse mapped = new HealthProfileResponse();
        mapped.setId(202L);

        HealthProfileUpdateRequest request = HealthProfileUpdateRequest.builder()
                .fullName("Adult")
                .dateOfBirth(profile.getDateOfBirth())
                .gender(Gender.OTHER)
                .height(null)
                .weight(new java.math.BigDecimal("64.0"))
                .build();

        when(healthProfileRepository.findByIdForUpdateAndDeletedAtIsNull(202L)).thenReturn(Optional.of(profile));
        when(healthProfileRepository.save(profile)).thenReturn(profile);
        when(healthProfileMapper.toResponse(profile)).thenReturn(mapped);
        when(growthRecordRepository.findByHealthProfileIdAndRecordDate(202L, today)).thenReturn(Optional.of(existingTodayRecord));
        when(growthRecordRepository.save(existingTodayRecord)).thenReturn(existingTodayRecord);

        healthProfileService.updateHealthProfile(202L, request);

        verify(growthRecordRepository).save(existingTodayRecord);
        assertEquals(new java.math.BigDecimal("160.0"), existingTodayRecord.getHeightCm());
        assertEquals(new java.math.BigDecimal("64.0"), existingTodayRecord.getWeightKg());
        assertEquals(new java.math.BigDecimal("25.0"), existingTodayRecord.getBmi());
    }

    @Test
    void getFamilyHealthProfiles_batchesLatestGrowthMetrics() {
        HealthProfile firstProfile = HealthProfile.builder()
                .fullName("First")
                .dateOfBirth(LocalDate.of(2010, 1, 1))
                .gender(Gender.OTHER)
                .build();
        firstProfile.setId(301L);
        HealthProfile secondProfile = HealthProfile.builder()
                .fullName("Second")
                .dateOfBirth(LocalDate.of(2012, 1, 1))
                .gender(Gender.OTHER)
                .build();
        secondProfile.setId(302L);

        HealthProfileResponse firstResponse = HealthProfileResponse.builder().id(301L).build();
        HealthProfileResponse secondResponse = HealthProfileResponse.builder().id(302L).build();
        GrowthRecord firstHeight = GrowthRecord.builder()
                .healthProfile(firstProfile)
                .recordDate(LocalDate.of(2024, 1, 1))
                .heightCm(new java.math.BigDecimal("120.0"))
                .build();
        GrowthRecord secondWeight = GrowthRecord.builder()
                .healthProfile(secondProfile)
                .recordDate(LocalDate.of(2024, 2, 1))
                .weightKg(new java.math.BigDecimal("35.0"))
                .build();

        when(healthProfileRepository.findReadableByFamilyIdAndDeletedAtIsNull(10L))
                .thenReturn(List.of(firstProfile, secondProfile));
        when(healthProfileMapper.toResponse(firstProfile)).thenReturn(firstResponse);
        when(healthProfileMapper.toResponse(secondProfile)).thenReturn(secondResponse);
        when(growthRecordRepository.findLatestHeightByHealthProfileIds(List.of(301L, 302L)))
                .thenReturn(List.of(firstHeight));
        when(growthRecordRepository.findLatestWeightByHealthProfileIds(List.of(301L, 302L)))
                .thenReturn(List.of(secondWeight));

        List<HealthProfileResponse> responses = healthProfileService.getFamilyHealthProfiles(10L);

        verify(familyRepository, never()).existsById(10L);

        assertEquals(2, responses.size());
        assertEquals(new java.math.BigDecimal("120.0"), responses.get(0).getHeight());
        assertNull(responses.get(0).getWeight());
        assertNull(responses.get(1).getHeight());
        assertEquals(new java.math.BigDecimal("35.0"), responses.get(1).getWeight());
        verify(growthRecordRepository, never())
                .findFirstByHealthProfileIdAndHeightCmIsNotNullOrderByRecordDateDescIdDesc(any());
        verify(growthRecordRepository, never())
                .findFirstByHealthProfileIdAndWeightKgIsNotNullOrderByRecordDateDescIdDesc(any());
    }
    @Test
    void getFamilyHealthProfiles_prefersFamilyProfileOverSharedPersonalProfileForSameMember() {
        HealthProfile personalProfile = HealthProfile.builder()
                .user(user)
                .fullName("Shared personal profile")
                .isChild(false)
                .build();
        personalProfile.setId(303L);

        HealthProfile familyProfile = HealthProfile.builder()
                .user(user)
                .family(family)
                .fullName("Family profile")
                .isChild(false)
                .build();
        familyProfile.setId(304L);

        HealthProfile dependent = HealthProfile.builder()
                .family(family)
                .fullName("Dependent")
                .isChild(true)
                .build();
        dependent.setId(305L);

        HealthProfileResponse familyResponse = HealthProfileResponse.builder().id(304L).build();
        HealthProfileResponse dependentResponse = HealthProfileResponse.builder().id(305L).build();

        when(healthProfileRepository.findReadableByFamilyIdAndDeletedAtIsNull(10L))
                .thenReturn(List.of(personalProfile, familyProfile, dependent));
        when(healthProfileMapper.toResponse(familyProfile)).thenReturn(familyResponse);
        when(healthProfileMapper.toResponse(dependent)).thenReturn(dependentResponse);
        when(growthRecordRepository.findLatestHeightByHealthProfileIds(List.of(304L, 305L)))
                .thenReturn(List.of());
        when(growthRecordRepository.findLatestWeightByHealthProfileIds(List.of(304L, 305L)))
                .thenReturn(List.of());

        List<HealthProfileResponse> responses = healthProfileService.getFamilyHealthProfiles(10L);

        assertEquals(List.of(304L, 305L), responses.stream().map(HealthProfileResponse::getId).toList());
        verify(healthProfileMapper, never()).toResponse(personalProfile);
    }
    @Test
    void enrichWithHeightAndWeight_independentLatestMetricEnrichment() {
        HealthProfile profile = HealthProfile.builder()
                .fullName("Child")
                .dateOfBirth(LocalDate.of(2020, 1, 1))
                .gender(Gender.OTHER)
                .build();
        profile.setId(203L);

        HealthProfileResponse mapped = new HealthProfileResponse();
        mapped.setId(203L);

        com.medicare.backend.features.growth.entity.GrowthRecord latestHeightRecord =
                com.medicare.backend.features.growth.entity.GrowthRecord.builder()
                        .healthProfile(profile)
                        .recordDate(LocalDate.of(2024, 1, 10))
                        .heightCm(new java.math.BigDecimal("115.0"))
                        .weightKg(null)
                        .build();

        com.medicare.backend.features.growth.entity.GrowthRecord latestWeightRecord =
                com.medicare.backend.features.growth.entity.GrowthRecord.builder()
                        .healthProfile(profile)
                        .recordDate(LocalDate.of(2024, 2, 1))
                        .heightCm(null)
                        .weightKg(new java.math.BigDecimal("22.5"))
                        .build();

        when(familySecurityUtil.checkCanReadHealthProfile(203L)).thenReturn(profile);
        when(healthProfileMapper.toResponse(profile)).thenReturn(mapped);
        when(growthRecordRepository.findFirstByHealthProfileIdAndHeightCmIsNotNullOrderByRecordDateDescIdDesc(203L))
                .thenReturn(Optional.of(latestHeightRecord));
        when(growthRecordRepository.findFirstByHealthProfileIdAndWeightKgIsNotNullOrderByRecordDateDescIdDesc(203L))
                .thenReturn(Optional.of(latestWeightRecord));

        HealthProfileResponse response = healthProfileService.getHealthProfileById(203L);

        assertEquals(new java.math.BigDecimal("115.0"), response.getHeight());
        assertEquals(new java.math.BigDecimal("22.5"), response.getWeight());
        verify(healthProfileRepository, never()).findByIdAndDeletedAtIsNull(203L);
    }

    @Test
    void deleteHealthProfile_cancelsNonterminalDependencies_andPreservesTerminalAndHistoricalData() {
        HealthProfile profile = HealthProfile.builder()
                .user(user)
                .fullName("Parent")
                .dateOfBirth(LocalDate.of(1995, 1, 1))
                .gender(Gender.OTHER)
                .build();
        profile.setId(103L);

        // Appointments: 1 nonterminal (SCHEDULED), 2 terminal (COMPLETED, CANCELLED)
        Appointment scheduledApp = Appointment.builder().healthProfile(profile).status(AppointmentStatus.SCHEDULED).build();
        Appointment completedApp = Appointment.builder().healthProfile(profile).status(AppointmentStatus.COMPLETED).build();
        Appointment cancelledApp = Appointment.builder().healthProfile(profile).status(AppointmentStatus.CANCELLED).build();

        // BookingRequests: 4 nonterminal (PENDING, APPROVED, ACTIVE, RESTRICTED), 3 terminal (COMPLETED, REJECTED, CANCELLED)
        BookingRequest pendingBooking = BookingRequest.builder().healthProfile(profile).status(BookingStatus.PENDING).build();
        BookingRequest approvedBooking = BookingRequest.builder().healthProfile(profile).status(BookingStatus.APPROVED).build();
        BookingRequest activeBooking = BookingRequest.builder().healthProfile(profile).status(BookingStatus.ACTIVE).build();
        BookingRequest restrictedBooking = BookingRequest.builder().healthProfile(profile).status(BookingStatus.RESTRICTED).build();
        BookingRequest completedBooking = BookingRequest.builder().healthProfile(profile).status(BookingStatus.COMPLETED).build();
        BookingRequest rejectedBooking = BookingRequest.builder().healthProfile(profile).status(BookingStatus.REJECTED).build();
        BookingRequest cancelledBooking = BookingRequest.builder().healthProfile(profile).status(BookingStatus.CANCELLED).build();

        // Medications: 1 nonterminal (ACTIVE), 2 terminal (COMPLETED, CANCELLED)
        Medication activeMed = Medication.builder().healthProfile(profile).status(MedicationStatus.ACTIVE).frequency(MedicationFrequency.DAILY).startDate(LocalDate.of(2024, 1, 1)).medicineName("Med A").build();
        Medication completedMed = Medication.builder().healthProfile(profile).status(MedicationStatus.COMPLETED).frequency(MedicationFrequency.DAILY).startDate(LocalDate.of(2024, 1, 1)).medicineName("Med B").build();
        Medication cancelledMed = Medication.builder().healthProfile(profile).status(MedicationStatus.CANCELLED).frequency(MedicationFrequency.DAILY).startDate(LocalDate.of(2024, 1, 1)).medicineName("Med C").build();

        doNothing().when(familySecurityUtil).checkCanWriteHealthProfile(103L);
        when(healthProfileRepository.findByIdForUpdateAndDeletedAtIsNull(103L)).thenReturn(Optional.of(profile));
        when(familySecurityUtil.getFamilyIdsForProfile(profile)).thenReturn(List.of(10L, 20L));
        when(appointmentRepository.findAllByHealthProfileId(103L)).thenReturn(List.of(scheduledApp, completedApp, cancelledApp));
        when(bookingRequestRepository.findAllByHealthProfileId(103L)).thenReturn(
                List.of(pendingBooking, approvedBooking, activeBooking, restrictedBooking, completedBooking, rejectedBooking, cancelledBooking));
        when(medicationRepository.findAllByHealthProfileId(103L)).thenReturn(List.of(activeMed, completedMed, cancelledMed));
        when(cacheManager.getCache("dashboard")).thenReturn(dashboardCache);

        healthProfileService.deleteHealthProfile(103L);

        // 1. Same timestamp for profile deletedAt and grant revocation
        ArgumentCaptor<Instant> grantTimestampCaptor = ArgumentCaptor.forClass(Instant.class);
        verify(profilePrivacyGrantRepository).revokeActiveGrantsForProfile(eq(103L), grantTimestampCaptor.capture());
        assertNotNull(profile.getDeletedAt());
        assertEquals(profile.getDeletedAt(), grantTimestampCaptor.getValue());
        verify(healthProfileRepository).save(profile);

        // 2. Appointment transitions: only SCHEDULED -> CANCELLED
        assertEquals(AppointmentStatus.CANCELLED, scheduledApp.getStatus());
        assertEquals(AppointmentStatus.COMPLETED, completedApp.getStatus());
        assertEquals(AppointmentStatus.CANCELLED, cancelledApp.getStatus());
        ArgumentCaptor<List<Appointment>> appCaptor = ArgumentCaptor.forClass(List.class);
        verify(appointmentRepository).saveAll(appCaptor.capture());
        assertEquals(1, appCaptor.getValue().size());
        assertTrue(appCaptor.getValue().contains(scheduledApp));

        // 3. Booking transitions: PENDING/APPROVED/ACTIVE/RESTRICTED -> CANCELLED + reason
        String expectedReason = "Hồ sơ sức khỏe đã bị xóa";
        assertEquals(BookingStatus.CANCELLED, pendingBooking.getStatus());
        assertEquals(expectedReason, pendingBooking.getCancellationReason());
        assertEquals(BookingStatus.CANCELLED, approvedBooking.getStatus());
        assertEquals(expectedReason, approvedBooking.getCancellationReason());
        assertEquals(BookingStatus.CANCELLED, activeBooking.getStatus());
        assertEquals(expectedReason, activeBooking.getCancellationReason());
        assertEquals(BookingStatus.CANCELLED, restrictedBooking.getStatus());
        assertEquals(expectedReason, restrictedBooking.getCancellationReason());
        assertEquals(BookingStatus.COMPLETED, completedBooking.getStatus());
        assertNull(completedBooking.getCancellationReason());
        assertEquals(BookingStatus.REJECTED, rejectedBooking.getStatus());
        assertNull(rejectedBooking.getCancellationReason());
        assertEquals(BookingStatus.CANCELLED, cancelledBooking.getStatus());
        assertNull(cancelledBooking.getCancellationReason());

        ArgumentCaptor<List<BookingRequest>> bookingCaptor = ArgumentCaptor.forClass(List.class);
        verify(bookingRequestRepository).saveAll(bookingCaptor.capture());
        assertEquals(4, bookingCaptor.getValue().size());
        assertTrue(bookingCaptor.getValue().contains(pendingBooking));
        assertTrue(bookingCaptor.getValue().contains(approvedBooking));
        assertTrue(bookingCaptor.getValue().contains(activeBooking));
        assertTrue(bookingCaptor.getValue().contains(restrictedBooking));

        // 4. Medication transitions: only ACTIVE -> CANCELLED
        assertEquals(MedicationStatus.CANCELLED, activeMed.getStatus());
        assertEquals(MedicationStatus.COMPLETED, completedMed.getStatus());
        assertEquals(MedicationStatus.CANCELLED, cancelledMed.getStatus());
        ArgumentCaptor<List<Medication>> medCaptor = ArgumentCaptor.forClass(List.class);
        verify(medicationRepository).saveAll(medCaptor.capture());
        assertEquals(1, medCaptor.getValue().size());
        assertTrue(medCaptor.getValue().contains(activeMed));

        // 5. Preserves growth historical records (never deleted)
        verify(growthRecordRepository, never()).delete(any());
        verify(growthRecordRepository, never()).deleteAll(any());

        // 6. Cache eviction for all family IDs
        verify(dashboardCache).evict(10L);
        verify(dashboardCache).evict(20L);
    }

    @Test
    void deleteHealthProfile_whenNoDependenciesToCancel_doesNotCallSaveAll() {
        HealthProfile profile = HealthProfile.builder()
                .user(user)
                .fullName("Parent")
                .dateOfBirth(LocalDate.of(1995, 1, 1))
                .gender(Gender.OTHER)
                .build();
        profile.setId(104L);

        Appointment completedApp = Appointment.builder().healthProfile(profile).status(AppointmentStatus.COMPLETED).build();
        BookingRequest completedBooking = BookingRequest.builder().healthProfile(profile).status(BookingStatus.COMPLETED).build();
        Medication completedMed = Medication.builder().healthProfile(profile).status(MedicationStatus.COMPLETED).frequency(MedicationFrequency.DAILY).startDate(LocalDate.of(2024, 1, 1)).medicineName("Med").build();

        doNothing().when(familySecurityUtil).checkCanWriteHealthProfile(104L);
        when(healthProfileRepository.findByIdForUpdateAndDeletedAtIsNull(104L)).thenReturn(Optional.of(profile));
        when(familySecurityUtil.getFamilyIdsForProfile(profile)).thenReturn(List.of(10L));
        when(appointmentRepository.findAllByHealthProfileId(104L)).thenReturn(List.of(completedApp));
        when(bookingRequestRepository.findAllByHealthProfileId(104L)).thenReturn(List.of(completedBooking));
        when(medicationRepository.findAllByHealthProfileId(104L)).thenReturn(List.of(completedMed));
        when(cacheManager.getCache("dashboard")).thenReturn(dashboardCache);

        healthProfileService.deleteHealthProfile(104L);

        verify(appointmentRepository, never()).saveAll(any());
        verify(bookingRequestRepository, never()).saveAll(any());
        verify(medicationRepository, never()).saveAll(any());
        verify(dashboardCache).evict(10L);
    }

    @Test
    void deleteHealthProfile_handlesNullCacheGracefully() {
        HealthProfile profile = HealthProfile.builder()
                .user(user)
                .fullName("Parent")
                .dateOfBirth(LocalDate.of(1995, 1, 1))
                .gender(Gender.OTHER)
                .build();
        profile.setId(105L);

        doNothing().when(familySecurityUtil).checkCanWriteHealthProfile(105L);
        when(healthProfileRepository.findByIdForUpdateAndDeletedAtIsNull(105L)).thenReturn(Optional.of(profile));
        when(familySecurityUtil.getFamilyIdsForProfile(profile)).thenReturn(List.of(10L));
        when(appointmentRepository.findAllByHealthProfileId(105L)).thenReturn(List.of());
        when(bookingRequestRepository.findAllByHealthProfileId(105L)).thenReturn(List.of());
        when(medicationRepository.findAllByHealthProfileId(105L)).thenReturn(List.of());
        when(cacheManager.getCache("dashboard")).thenReturn(null);

        healthProfileService.deleteHealthProfile(105L);

        assertNotNull(profile.getDeletedAt());
        verify(healthProfileRepository).save(profile);
    }

    @Test
    void updateHealthProfile_repeatingSameMeasurementOnSameBusinessDay_updatesExistingRecordWithoutDuplicateWritesOrSemanticChange() {
        HealthProfile profile = HealthProfile.builder()
                .fullName("Parent")
                .dateOfBirth(LocalDate.of(1995, 1, 1))
                .gender(Gender.OTHER)
                .build();
        profile.setId(100L);

        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        com.medicare.backend.features.growth.entity.GrowthRecord existingRecord =
                com.medicare.backend.features.growth.entity.GrowthRecord.builder()
                        .healthProfile(profile)
                        .recordDate(today)
                        .heightCm(new java.math.BigDecimal("170.0"))
                        .weightKg(new java.math.BigDecimal("65.0"))
                        .bmi(new java.math.BigDecimal("22.5"))
                        .notes("Cập nhật từ hồ sơ")
                        .build();

        HealthProfileResponse mapped = new HealthProfileResponse();
        mapped.setId(100L);

        HealthProfileUpdateRequest request = HealthProfileUpdateRequest.builder()
                .fullName("Parent")
                .dateOfBirth(profile.getDateOfBirth())
                .gender(Gender.OTHER)
                .height(new java.math.BigDecimal("170.0"))
                .weight(new java.math.BigDecimal("65.0"))
                .build();

        when(healthProfileRepository.findByIdForUpdateAndDeletedAtIsNull(100L)).thenReturn(Optional.of(profile));
        when(healthProfileRepository.save(profile)).thenReturn(profile);
        when(healthProfileMapper.toResponse(profile)).thenReturn(mapped);
        when(growthRecordRepository.findByHealthProfileIdAndRecordDate(100L, today)).thenReturn(Optional.of(existingRecord));
        when(growthRecordRepository.save(existingRecord)).thenReturn(existingRecord);

        healthProfileService.updateHealthProfile(100L, request);
        healthProfileService.updateHealthProfile(100L, request);

        verify(growthRecordRepository, times(2)).save(existingRecord);
        assertEquals(new java.math.BigDecimal("170.0"), existingRecord.getHeightCm());
        assertEquals(new java.math.BigDecimal("65.0"), existingRecord.getWeightKg());
        assertEquals(new java.math.BigDecimal("22.5"), existingRecord.getBmi());
        assertEquals(today, existingRecord.getRecordDate());
    }

    @Test
    void updateHealthProfile_isAnnotatedWithTransactionalBoundary() throws NoSuchMethodException {
        java.lang.reflect.Method method = HealthProfileServiceImpl.class.getMethod("updateHealthProfile", Long.class, HealthProfileUpdateRequest.class);
        org.springframework.transaction.annotation.Transactional transactional = method.getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        assertNotNull(transactional, "updateHealthProfile must be annotated with @Transactional to enforce atomic transaction boundary");
    }

    @Test
    void updateHealthProfile_whenGrowthRecordSaveFails_propagatesExceptionForTransactionRollback() {
        HealthProfile profile = HealthProfile.builder()
                .fullName("Parent")
                .dateOfBirth(LocalDate.of(1995, 1, 1))
                .gender(Gender.OTHER)
                .build();
        profile.setId(100L);

        HealthProfileUpdateRequest request = HealthProfileUpdateRequest.builder()
                .fullName("Parent Updated")
                .dateOfBirth(profile.getDateOfBirth())
                .gender(Gender.OTHER)
                .height(new java.math.BigDecimal("170.0"))
                .weight(new java.math.BigDecimal("65.0"))
                .build();

        when(healthProfileRepository.findByIdForUpdateAndDeletedAtIsNull(100L)).thenReturn(Optional.of(profile));
        when(healthProfileRepository.save(profile)).thenReturn(profile);
        when(growthRecordRepository.findByHealthProfileIdAndRecordDate(eq(100L), any(LocalDate.class))).thenReturn(Optional.empty());
        doThrow(new org.springframework.dao.DataIntegrityViolationException("Growth record save failed"))
                .when(growthRecordRepository).save(any());

        assertThrows(org.springframework.dao.DataIntegrityViolationException.class,
                () -> healthProfileService.updateHealthProfile(100L, request));
    }

    @Test
    void createHealthProfile_personalProfile_provisionsViewGrantsInBatch_whenOwnerInMultipleFamilies() {
        HealthProfileCreateRequest request = HealthProfileCreateRequest.builder()
                .fullName("Personal Profile")
                .dateOfBirth(LocalDate.of(1995, 1, 1))
                .gender(Gender.OTHER)
                .build();

        Family family1 = Family.builder().name("Family One").build();
        family1.setId(10L);
        Family family2 = Family.builder().name("Family Two").build();
        family2.setId(20L);

        FamilyMember member1 = FamilyMember.builder().family(family1).user(user).role(FamilyRole.OWNER).build();
        FamilyMember member2 = FamilyMember.builder().family(family2).user(user).role(FamilyRole.OWNER).build();

        HealthProfile savedProfile = HealthProfile.builder()
                .user(user)
                .fullName("Personal Profile")
                .dateOfBirth(LocalDate.of(1995, 1, 1))
                .gender(Gender.OTHER)
                .isChild(false)
                .build();
        savedProfile.setId(100L);

        HealthProfileResponse mappedResponse = HealthProfileResponse.builder()
                .id(100L)
                .fullName("Personal Profile")
                .build();

        when(userRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(user));
        when(healthProfileRepository.existsByUserIdAndFamilyIsNullAndDeletedAtIsNull(1L)).thenReturn(false);
        when(healthProfileRepository.save(any(HealthProfile.class))).thenReturn(savedProfile);
        when(healthProfileMapper.toResponse(savedProfile)).thenReturn(mappedResponse);
        when(familyMemberRepository.findAllByUserIdWithFamily(1L)).thenReturn(List.of(member1, member2));
        when(profilePrivacyGrantRepository.findAllByProfileIdAndFamilyIdIn(eq(100L), any()))
                .thenReturn(List.of());

        HealthProfileResponse response = healthProfileService.createHealthProfile(1L, request);

        assertNotNull(response);
        assertEquals(100L, response.getId());

        verify(profilePrivacyGrantRepository, times(1))
                .findAllByProfileIdAndFamilyIdIn(eq(100L), org.mockito.ArgumentMatchers.argThat(
                        collection -> collection != null && collection.containsAll(List.of(10L, 20L)) && collection.size() == 2));

        ArgumentCaptor<List<com.medicare.backend.features.healthprofile.entity.ProfilePrivacyGrant>> grantCaptor =
                ArgumentCaptor.forClass(List.class);
        verify(profilePrivacyGrantRepository, times(1)).saveAll(grantCaptor.capture());

        List<com.medicare.backend.features.healthprofile.entity.ProfilePrivacyGrant> savedGrants = grantCaptor.getValue();
        assertEquals(2, savedGrants.size());
        assertTrue(savedGrants.stream().anyMatch(g -> g.getFamily().getId().equals(10L)
                && g.getAccessLevel() == com.medicare.backend.features.healthprofile.enums.PrivacyAccessLevel.VIEW
                && g.getRevokedAt() == null));
        assertTrue(savedGrants.stream().anyMatch(g -> g.getFamily().getId().equals(20L)
                && g.getAccessLevel() == com.medicare.backend.features.healthprofile.enums.PrivacyAccessLevel.VIEW
                && g.getRevokedAt() == null));

        verify(profilePrivacyGrantRepository, never()).findByProfileIdAndFamilyId(org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.anyLong());
        verify(profilePrivacyGrantRepository, never()).save(any(com.medicare.backend.features.healthprofile.entity.ProfilePrivacyGrant.class));
    }
}
