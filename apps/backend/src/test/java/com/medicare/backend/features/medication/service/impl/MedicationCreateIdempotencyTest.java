package com.medicare.backend.features.medication.service.impl;

import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.core.exception.DuplicateResourceException;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.family.util.FamilySecurityUtil;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import com.medicare.backend.features.healthprofile.repository.HealthProfileRepository;
import com.medicare.backend.features.cabinet.repository.CabinetMedicineRepository;
import com.medicare.backend.features.cabinet.repository.MedicineCabinetRepository;
import com.medicare.backend.features.medication.dto.request.CreateMedicationRequest;
import com.medicare.backend.features.medication.dto.response.MedicationResponse;
import com.medicare.backend.features.medication.entity.Medication;
import com.medicare.backend.features.medication.entity.MedicationCreateIdempotencyRecord;
import com.medicare.backend.features.medication.enums.MedicationFrequency;
import com.medicare.backend.features.medication.mapper.MedicationMapper;
import com.medicare.backend.features.medication.repository.MedicationCreateIdempotencyRecordRepository;
import com.medicare.backend.features.medication.repository.MedicationLogRepository;
import com.medicare.backend.features.medication.repository.MedicationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cache.CacheManager;
import org.springframework.security.access.AccessDeniedException;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MedicationCreateIdempotencyTest {

    private static final Long USER_ID = 12L;
    private static final Long PROFILE_ID = 7L;
    private static final Long MEDICATION_ID = 45L;
    private static final String KEY = "ocr-line-fixture-uuid";

    @Mock private MedicationRepository medicationRepository;
    @Mock private MedicationLogRepository medicationLogRepository;
    @Mock private HealthProfileRepository healthProfileRepository;
    @Mock private MedicineCabinetRepository medicineCabinetRepository;
    @Mock private CabinetMedicineRepository cabinetMedicineRepository;
    @Mock private MedicationMapper medicationMapper;
    @Mock private FamilySecurityUtil familySecurityUtil;
    @Mock private CacheManager cacheManager;
    @Mock private MedicationCreateIdempotencyRecordRepository idempotencyRepository;

    @InjectMocks
    private MedicationServiceImpl medicationService;

    private HealthProfile profile;
    private User user;
    private CreateMedicationRequest request;

    @BeforeEach
    void setUp() {
        profile = HealthProfile.builder().build();
        profile.setId(PROFILE_ID);
        user = User.builder().email("synthetic@example.test").fullName("Synthetic User").build();
        user.setId(USER_ID);
        request = CreateMedicationRequest.builder()
                .medicineName("Fixture medication")
                .frequency(MedicationFrequency.DAILY)
                .timesPerDay(1)
                .timeSlots(java.util.List.of("08:00"))
                .startDate(LocalDate.now().plusDays(30))
                .endDate(LocalDate.now().plusDays(31))
                .build();

        lenient().when(healthProfileRepository.findById(PROFILE_ID)).thenReturn(Optional.of(profile));
        lenient().when(familySecurityUtil.getCurrentUser()).thenReturn(user);
        lenient().when(medicationMapper.toEntity(any(CreateMedicationRequest.class))).thenAnswer(invocation ->
                Medication.builder()
                        .medicineName(invocation.<CreateMedicationRequest>getArgument(0).getMedicineName())
                        .frequency(invocation.<CreateMedicationRequest>getArgument(0).getFrequency())
                        .timesPerDay(invocation.<CreateMedicationRequest>getArgument(0).getTimesPerDay())
                        .timeSlots(String.join(",", invocation.<CreateMedicationRequest>getArgument(0).getTimeSlots()))
                        .startDate(invocation.<CreateMedicationRequest>getArgument(0).getStartDate())
                        .endDate(invocation.<CreateMedicationRequest>getArgument(0).getEndDate())
                        .build());
        lenient().when(medicationMapper.stringToList(anyString())).thenAnswer(invocation ->
                Arrays.asList(((String) invocation.getArgument(0)).split(",")));
        lenient().when(medicationLogRepository.findAllByMedicationIdAndScheduledTimeBetween(
                anyLong(), any(), any())).thenReturn(java.util.List.of());
        lenient().when(medicationRepository.save(any(Medication.class))).thenAnswer(invocation -> {
            Medication medication = invocation.getArgument(0);
            medication.setId(MEDICATION_ID);
            return medication;
        });
        lenient().when(medicationMapper.toMedicationResponse(any(Medication.class))).thenAnswer(invocation -> {
            Medication medication = invocation.getArgument(0);
            return MedicationResponse.builder()
                    .id(medication.getId())
                    .healthProfileId(medication.getHealthProfile().getId())
                    .medicineName(medication.getMedicineName())
                    .build();
        });
    }

    @Test
    void firstRequestCreatesMedicationAndCompletesScopedClaim() {
        MedicationCreateIdempotencyRecord claim = newClaim();
        when(idempotencyRepository.tryClaim(eq(USER_ID), eq(PROFILE_ID), anyString(), anyString()))
                .thenAnswer(invocation -> {
                    claim.setKeyHash(invocation.getArgument(2));
                    claim.setRequestHash(invocation.getArgument(3));
                    return 1;
                });
        when(idempotencyRepository.findByUserIdAndHealthProfileIdAndKeyHash(
                eq(USER_ID), eq(PROFILE_ID), anyString())).thenReturn(Optional.of(claim));

        MedicationResponse response = medicationService.createMedication(PROFILE_ID, request, KEY);

        assertEquals(MEDICATION_ID, response.getId());
        ArgumentCaptor<String> keyHash = ArgumentCaptor.forClass(String.class);
        verify(idempotencyRepository).tryClaim(eq(USER_ID), eq(PROFILE_ID), keyHash.capture(), anyString());
        assertEquals(IDEMPOTENCY_HASH_LENGTH, keyHash.getValue().length());
        assertNotEquals(KEY, keyHash.getValue());
        assertEquals("COMPLETED", claim.getStatus());
        assertEquals(MEDICATION_ID, claim.getMedicationId());
        assertNotNull(claim.getRequestHash());
        verify(idempotencyRepository).save(claim);
        verify(medicationRepository).save(any(Medication.class));
        verify(medicationLogRepository).saveAll(anyList());
    }

    @Test
    void retryAfterConcurrentWinnerReturnsExistingMedicationWithoutCreatingAgain() {
        Medication existingMedication = medication(MEDICATION_ID);
        MedicationCreateIdempotencyRecord completed = completedClaim("matching-request-hash");
        when(idempotencyRepository.findByUserIdAndHealthProfileIdAndKeyHash(
                eq(USER_ID), eq(PROFILE_ID), anyString())).thenReturn(Optional.of(completed));
        when(medicationRepository.findById(MEDICATION_ID)).thenReturn(Optional.of(existingMedication));

        // Use the real request digest captured by the first call to make the replay payload match.
        when(idempotencyRepository.tryClaim(eq(USER_ID), eq(PROFILE_ID), anyString(), anyString()))
                .thenAnswer(invocation -> {
                    String requestHash = invocation.getArgument(3);
                    completed.setRequestHash(requestHash);
                    return 0;
                });

        MedicationResponse response = medicationService.createMedication(PROFILE_ID, request, KEY);

        assertEquals(MEDICATION_ID, response.getId());
        verify(medicationRepository, never()).save(any(Medication.class));
        verify(medicationMapper, never()).toEntity(any(CreateMedicationRequest.class));
        verify(medicationLogRepository, never()).saveAll(anyList());
        verify(idempotencyRepository, never()).save(any(MedicationCreateIdempotencyRecord.class));
    }

    @Test
    void sameKeyWithDifferentPayloadReturnsConflictWithoutCreatingMedication() {
        MedicationCreateIdempotencyRecord completed = completedClaim("different-request-hash");
        when(idempotencyRepository.tryClaim(eq(USER_ID), eq(PROFILE_ID), anyString(), anyString())).thenReturn(0);
        when(idempotencyRepository.findByUserIdAndHealthProfileIdAndKeyHash(
                eq(USER_ID), eq(PROFILE_ID), anyString())).thenReturn(Optional.of(completed));

        assertThrows(DuplicateResourceException.class,
                () -> medicationService.createMedication(PROFILE_ID, request, KEY));

        verify(medicationRepository, never()).save(any(Medication.class));
    }

    @Test
    void deletedMedicationCannotBeRecreatedByReplayingItsConsumedKey() {
        MedicationCreateIdempotencyRecord completed = completedClaim("matching-request-hash");
        when(idempotencyRepository.tryClaim(eq(USER_ID), eq(PROFILE_ID), anyString(), anyString()))
                .thenAnswer(invocation -> {
                    completed.setRequestHash(invocation.getArgument(3));
                    return 0;
                });
        when(idempotencyRepository.findByUserIdAndHealthProfileIdAndKeyHash(
                eq(USER_ID), eq(PROFILE_ID), anyString())).thenReturn(Optional.of(completed));
        when(medicationRepository.findById(MEDICATION_ID)).thenReturn(Optional.empty());

        assertThrows(DuplicateResourceException.class,
                () -> medicationService.createMedication(PROFILE_ID, request, KEY));

        verify(medicationRepository, never()).save(any(Medication.class));
    }

    @Test
    void rejectsInvalidKeyAndDoesNotClaimOrCreate() {
        assertThrows(BadRequestException.class,
                () -> medicationService.createMedication(PROFILE_ID, request, "  "));
        assertThrows(BadRequestException.class,
                () -> medicationService.createMedication(PROFILE_ID, request, "k".repeat(129)));

        verifyNoInteractions(idempotencyRepository, medicationRepository);
    }

    @Test
    void authorizationFailureOccursBeforeIdempotencyClaim() {
        doThrow(new AccessDeniedException("synthetic fixture denial"))
                .when(familySecurityUtil).checkCanWriteHealthProfile(PROFILE_ID);

        assertThrows(AccessDeniedException.class,
                () -> medicationService.createMedication(PROFILE_ID, request, KEY));

        verifyNoInteractions(idempotencyRepository);
        verify(medicationRepository, never()).save(any(Medication.class));
    }

    @Test
    void missingKeyKeepsLegacyCreateBehavior() {
        MedicationResponse response = medicationService.createMedication(PROFILE_ID, request);

        assertEquals(MEDICATION_ID, response.getId());
        verifyNoInteractions(idempotencyRepository);
        verify(medicationRepository).save(any(Medication.class));
    }

    private Medication medication(Long id) {
        Medication medication = Medication.builder()
                .healthProfile(profile)
                .medicineName(request.getMedicineName())
                .frequency(request.getFrequency())
                .timesPerDay(request.getTimesPerDay())
                .timeSlots(String.join(",", request.getTimeSlots()))
                .startDate(request.getStartDate())
                .endDate(request.getEndDate())
                .build();
        medication.setId(id);
        return medication;
    }

    private MedicationCreateIdempotencyRecord newClaim() {
        return MedicationCreateIdempotencyRecord.builder()
                .userId(USER_ID)
                .healthProfileId(PROFILE_ID)
                .keyHash("0".repeat(IDEMPOTENCY_HASH_LENGTH))
                .requestHash("pending")
                .status("IN_PROGRESS")
                .build();
    }

    private MedicationCreateIdempotencyRecord completedClaim(String requestHash) {
        return MedicationCreateIdempotencyRecord.builder()
                .userId(USER_ID)
                .healthProfileId(PROFILE_ID)
                .keyHash("1".repeat(IDEMPOTENCY_HASH_LENGTH))
                .requestHash(requestHash)
                .status("COMPLETED")
                .medicationId(MEDICATION_ID)
                .build();
    }

    private static final int IDEMPOTENCY_HASH_LENGTH = 64;
}
