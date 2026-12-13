package com.medicare.backend.features.medication.service.impl;

import com.medicare.backend.features.family.util.FamilySecurityUtil;
import com.medicare.backend.features.family.entity.Family;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import com.medicare.backend.features.healthprofile.repository.HealthProfileRepository;
import com.medicare.backend.features.cabinet.repository.CabinetMedicineRepository;
import com.medicare.backend.features.cabinet.repository.MedicineCabinetRepository;
import com.medicare.backend.features.medication.dto.request.CheckInMedicationRequest;
import com.medicare.backend.features.medication.dto.request.CreateMedicationRequest;
import com.medicare.backend.features.medication.dto.request.UpdateMedicationRequest;
import com.medicare.backend.features.medication.entity.Medication;
import com.medicare.backend.features.medication.entity.MedicationLog;
import com.medicare.backend.features.cabinet.entity.CabinetMedicine;
import com.medicare.backend.features.cabinet.entity.MedicineCabinet;
import com.medicare.backend.features.medication.enums.MedicationFrequency;
import com.medicare.backend.features.medication.enums.MedicationStatus;
import com.medicare.backend.features.medication.mapper.MedicationMapper;
import com.medicare.backend.features.medication.repository.MedicationLogRepository;
import com.medicare.backend.features.medication.repository.MedicationRepository;
import com.medicare.backend.core.exception.BadRequestException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cache.CacheManager;
import org.springframework.security.access.AccessDeniedException;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.Instant;
import java.util.TimeZone;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class MedicationServiceImplTest {

    @Mock
    private MedicationRepository medicationRepository;

    @Mock
    private MedicationLogRepository medicationLogRepository;

    @Mock
    private HealthProfileRepository healthProfileRepository;

    @Mock
    private MedicineCabinetRepository medicineCabinetRepository;

    @Mock
    private CabinetMedicineRepository cabinetMedicineRepository;

    @Mock
    private FamilySecurityUtil familySecurityUtil;

    @Mock
    private MedicationMapper medicationMapper;

    @Mock
    private CacheManager cacheManager;

    @InjectMocks
    private MedicationServiceImpl medicationService;

    @Captor
    private ArgumentCaptor<List<MedicationLog>> logsCaptor;

    private HealthProfile profile;

    @BeforeEach
    void setUp() {
        profile = HealthProfile.builder().build();
        profile.setId(1L);
    }

    @Test
    void createMedication_shouldLimitTo90Days_whenNoEndDate() {
        // Given
        CreateMedicationRequest request = new CreateMedicationRequest();
        request.setStartDate(LocalDate.now());
        request.setFrequency(MedicationFrequency.DAILY);
        request.setTimeSlots(List.of("08:00", "20:00"));
        // NO End Date -> Infinite schedule
        request.setEndDate(null);

        Medication mappedMedication = Medication.builder()
                .healthProfile(profile)
                .frequency(MedicationFrequency.DAILY)
                .startDate(LocalDate.now())
                .endDate(null)
                .timeSlots("08:00,20:00")
                .build();
        mappedMedication.setId(1L);

        doNothing().when(familySecurityUtil).checkCanWriteHealthProfile(any());
        when(healthProfileRepository.findById(1L)).thenReturn(Optional.of(profile));
        when(medicationMapper.toEntity(any())).thenReturn(mappedMedication);
        when(medicationRepository.save(any())).thenReturn(mappedMedication);
        when(medicationMapper.stringToList("08:00,20:00")).thenReturn(Arrays.asList("08:00", "20:00"));

        // When
        medicationService.createMedication(1L, request);

        // Then
        verify(medicationLogRepository).findAllByMedicationIdAndScheduledTimeBetween(
                eq(1L), any(Instant.class), any(Instant.class));
        verify(medicationLogRepository, never()).existsByMedicationIdAndScheduledTime(
                anyLong(), any(Instant.class));
        verify(medicationLogRepository).saveAll(logsCaptor.capture());
        List<MedicationLog> generatedLogs = logsCaptor.getValue();

        // 90-day horizon plus today, with 2 time slots per day.
        // Actual might be slightly less if timeslots for TODAY have already passed.
        // But definitely should not be infinite and should cap around 180 logs.
        assertTrue(generatedLogs.size() <= 182);
        assertTrue(generatedLogs.size() > 178); // Assert the 90-day horizon is working
    }

    @Test
    void createMedication_rejectsNullRequestBeforeAuthorizationOrPersistence() {
        assertThrows(BadRequestException.class,
                () -> medicationService.createMedication(1L, null));

        verifyNoInteractions(familySecurityUtil, healthProfileRepository, medicationRepository,
                medicationLogRepository);
    }

    @Test
    void createMedication_rejectsEndDateWithoutStartDateBeforePersistence() {
        CreateMedicationRequest request = new CreateMedicationRequest();
        request.setEndDate(LocalDate.now().plusDays(1));
        request.setFrequency(MedicationFrequency.AS_NEEDED);

        doNothing().when(familySecurityUtil).checkCanWriteHealthProfile(1L);
        when(healthProfileRepository.findById(1L)).thenReturn(Optional.of(profile));

        assertThrows(BadRequestException.class,
                () -> medicationService.createMedication(1L, request));

        verify(medicationRepository, never()).save(any());
        verifyNoInteractions(medicationLogRepository);
    }

    @Test
    void createMedication_asNeededDoesNotCreateFixedReminderLogs() {
        CreateMedicationRequest request = new CreateMedicationRequest();
        request.setStartDate(LocalDate.now());
        request.setFrequency(MedicationFrequency.AS_NEEDED);

        Medication mappedMedication = Medication.builder()
                .healthProfile(profile)
                .frequency(MedicationFrequency.AS_NEEDED)
                .startDate(LocalDate.now())
                .build();
        mappedMedication.setId(1L);

        doNothing().when(familySecurityUtil).checkCanWriteHealthProfile(any());
        when(healthProfileRepository.findById(1L)).thenReturn(Optional.of(profile));
        when(medicationMapper.toEntity(any())).thenReturn(mappedMedication);
        when(medicationRepository.save(any())).thenReturn(mappedMedication);

        medicationService.createMedication(1L, request);

        verify(medicationRepository).save(mappedMedication);
        verify(medicationLogRepository, never()).saveAll(anyList());
    }

    @Test
    void updateMedication_shouldDeleteFutureLogs_whenScheduleChanged() {
        // Given
        UpdateMedicationRequest request = new UpdateMedicationRequest();
        request.setFrequency(MedicationFrequency.EVERY_OTHER_DAY); // Changed from DAILY

        Medication existingMedication = Medication.builder()
                .healthProfile(profile)
                .frequency(MedicationFrequency.DAILY)
                .startDate(LocalDate.now())
                .endDate(LocalDate.now().plusDays(10))
                .timeSlots("08:00")
                .build();
        existingMedication.setId(1L);

        when(medicationRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(existingMedication));
        doNothing().when(familySecurityUtil).checkCanWriteHealthProfile(any());
        when(medicationRepository.save(any())).thenReturn(existingMedication);
        when(medicationMapper.stringToList("08:00")).thenReturn(Arrays.asList("08:00"));

        // Dummy future logs
        MedicationLog futureLog = new MedicationLog();
        futureLog.setStatus(com.medicare.backend.features.medication.enums.MedicationLogStatus.PENDING);
        futureLog.setScheduledTime(LocalDate.now().plusDays(5).atStartOfDay(ZoneId.of("Asia/Ho_Chi_Minh")).toInstant());
        when(medicationLogRepository.findAllByMedicationId(1L)).thenReturn(Arrays.asList(futureLog));

        // When
        medicationService.updateMedication(1L, request);

        // Then
        // Verify delete was called with future logs
        verify(medicationLogRepository).deleteAll(anyList());

        // Verify regeneration logic triggered (saveAll called for new logs)
        verify(medicationLogRepository).saveAll(anyList());
    }

    @Test
    void updateMedication_rejectsNullRequestBeforeLookupOrAuthorization() {
        assertThrows(BadRequestException.class,
                () -> medicationService.updateMedication(1L, null));

        verifyNoInteractions(medicationRepository, familySecurityUtil, medicationLogRepository);
    }

    @Test
    void medicationMutationContracts_failClosedBeforeRepositoryOrAuthorizationAccess() {
        CreateMedicationRequest oversizedCreateNotes = new CreateMedicationRequest();
        oversizedCreateNotes.setNotes("x".repeat(2001));
        UpdateMedicationRequest oversizedDosage = new UpdateMedicationRequest();
        oversizedDosage.setDosage("x".repeat(101));
        CheckInMedicationRequest oversizedLogNotes = CheckInMedicationRequest.builder()
                .status(com.medicare.backend.features.medication.enums.MedicationLogStatus.TAKEN)
                .notes("x".repeat(2001))
                .build();

        assertThrows(BadRequestException.class, () -> medicationService.createMedication(0L, oversizedCreateNotes));
        assertThrows(BadRequestException.class, () -> medicationService.updateMedication(0L, oversizedDosage));
        assertThrows(BadRequestException.class, () -> medicationService.completeMedication(0L));
        assertThrows(BadRequestException.class, () -> medicationService.deleteMedication(0L));
        assertThrows(BadRequestException.class, () -> medicationService.checkInMedicationLog(0L, oversizedLogNotes));

        verifyNoInteractions(
                medicationRepository,
                medicationLogRepository,
                healthProfileRepository,
                familySecurityUtil,
                medicineCabinetRepository,
                cabinetMedicineRepository,
                cacheManager
        );
    }

    @Test
    void completeMedication_activeMedicationRunsCompletionSideEffects() {
        Medication medication = Medication.builder()
                .healthProfile(profile)
                .status(MedicationStatus.ACTIVE)
                .build();
        medication.setId(1L);
        when(medicationRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(medication));
        when(medicationLogRepository.findAllByMedicationId(1L)).thenReturn(List.of());
        when(medicationRepository.save(medication)).thenReturn(medication);

        medicationService.completeMedication(1L);

        assertEquals(MedicationStatus.COMPLETED, medication.getStatus());
        verify(medicationRepository).save(medication);
        verify(medicationLogRepository).findAllByMedicationId(1L);
    }

    @Test
    void completeMedication_completedMedicationIsIdempotent() {
        Medication medication = Medication.builder()
                .healthProfile(profile)
                .status(MedicationStatus.COMPLETED)
                .build();
        medication.setId(1L);
        when(medicationRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(medication));

        medicationService.completeMedication(1L);

        verify(medicationRepository, never()).save(any());
        verifyNoInteractions(medicationLogRepository, cacheManager);
    }

    @Test
    void completeMedication_cancelledMedicationIsRejectedBeforeMutation() {
        Medication medication = Medication.builder()
                .healthProfile(profile)
                .status(MedicationStatus.CANCELLED)
                .build();
        medication.setId(1L);
        when(medicationRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(medication));

        assertThrows(com.medicare.backend.core.exception.BadRequestException.class,
                () -> medicationService.completeMedication(1L));

        assertEquals(MedicationStatus.CANCELLED, medication.getStatus());
        verify(medicationRepository, never()).save(any());
        verifyNoInteractions(medicationLogRepository, cacheManager);
    }

    @Test
    void updateMedication_completedMedicationRejectsScheduleChangeBeforeSave() {
        Medication medication = Medication.builder()
                .healthProfile(profile)
                .status(MedicationStatus.COMPLETED)
                .frequency(MedicationFrequency.DAILY)
                .timesPerDay(1)
                .startDate(LocalDate.now().minusDays(5))
                .build();
        medication.setId(1L);
        UpdateMedicationRequest request = UpdateMedicationRequest.builder()
                .frequency(MedicationFrequency.WEEKLY)
                .build();
        when(medicationRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(medication));

        assertThrows(com.medicare.backend.core.exception.BadRequestException.class,
                () -> medicationService.updateMedication(1L, request));

        verify(medicationRepository, never()).save(any());
        verifyNoInteractions(medicationLogRepository);
    }

    @Test
    void updateMedication_cancelledMedicationRejectsDateChangeBeforeSave() {
        Medication medication = Medication.builder()
                .healthProfile(profile)
                .status(MedicationStatus.CANCELLED)
                .frequency(MedicationFrequency.DAILY)
                .startDate(LocalDate.now().minusDays(5))
                .build();
        medication.setId(1L);
        UpdateMedicationRequest request = UpdateMedicationRequest.builder()
                .endDate(LocalDate.now().plusDays(10))
                .build();
        when(medicationRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(medication));

        assertThrows(com.medicare.backend.core.exception.BadRequestException.class,
                () -> medicationService.updateMedication(1L, request));

        verify(medicationRepository, never()).save(any());
        verifyNoInteractions(medicationLogRepository);
    }

    @Test
    void updateMedication_completedMedicationAllowsMetadataWithoutRegeneratingLogs() {
        Medication medication = Medication.builder()
                .healthProfile(profile)
                .status(MedicationStatus.COMPLETED)
                .frequency(MedicationFrequency.DAILY)
                .startDate(LocalDate.now().minusDays(5))
                .build();
        medication.setId(1L);
        UpdateMedicationRequest request = UpdateMedicationRequest.builder()
                .notes("Bổ sung ghi chú").build();
        when(medicationRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(medication));
        when(medicationRepository.save(medication)).thenReturn(medication);

        medicationService.updateMedication(1L, request);

        assertEquals("Bổ sung ghi chú", medication.getNotes());
        verify(medicationRepository).save(medication);
        verifyNoInteractions(medicationLogRepository);
    }

    @Test
    void notificationLogLookupChecksPermissionBeforeQueryingTheScopedLog() {
        when(familySecurityUtil.checkCanReadHealthProfile(1L))
                .thenThrow(new org.springframework.security.access.AccessDeniedException("denied"));
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
                () -> medicationService.getMedicationLog(1L, 99L));
        verifyNoInteractions(medicationLogRepository);
    }

    @Test
    void notificationLogLookupNeverFallsBackToAnotherProfile() {
        when(medicationLogRepository.findByIdAndMedicationHealthProfileId(99L, 1L))
                .thenReturn(Optional.empty());
        assertThrows(com.medicare.backend.core.exception.ResourceNotFoundException.class,
                () -> medicationService.getMedicationLog(1L, 99L));
        verify(familySecurityUtil).checkCanReadHealthProfile(1L);
        verify(medicationLogRepository, never()).findById(any());
    }

    @Test
    void getMedicationsForToday_usesBusinessTimezoneWhenJvmIsUtc() {
        TimeZone originalDefault = TimeZone.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"));

            when(medicationLogRepository.findAllActiveByProfileIdAndScheduledTimeBetween(
                    eq(1L), eq(MedicationStatus.ACTIVE), any(Instant.class), any(Instant.class)))
                    .thenReturn(List.of());

            medicationService.getMedicationsForToday(1L);

            ArgumentCaptor<Instant> startCaptor = ArgumentCaptor.forClass(Instant.class);
            ArgumentCaptor<Instant> endCaptor = ArgumentCaptor.forClass(Instant.class);
            verify(medicationLogRepository).findAllActiveByProfileIdAndScheduledTimeBetween(
                    eq(1L), eq(MedicationStatus.ACTIVE), startCaptor.capture(), endCaptor.capture());
            verifyNoInteractions(medicationRepository);

            ZoneId businessZone = ZoneId.of("Asia/Ho_Chi_Minh");
            LocalDate businessDate = LocalDate.now(businessZone);
            assertEquals(businessDate.atStartOfDay(businessZone).toInstant(), startCaptor.getValue());
            assertEquals(businessDate.plusDays(1).atStartOfDay(businessZone).toInstant(), endCaptor.getValue());
        } finally {
            TimeZone.setDefault(originalDefault);
        }
    }

    @Test
    void checkInMedicationLog_rejectsNullRequestBeforeLookup() {
        assertThrows(BadRequestException.class,
                () -> medicationService.checkInMedicationLog(1L, null));

        verifyNoInteractions(medicationLogRepository, familySecurityUtil,
                medicineCabinetRepository, cabinetMedicineRepository);
    }

    @Test
    void checkInMedicationLog_rejectsMissingStatusBeforeLookup() {
        CheckInMedicationRequest request = CheckInMedicationRequest.builder().build();

        assertThrows(BadRequestException.class,
                () -> medicationService.checkInMedicationLog(1L, request));

        verifyNoInteractions(medicationLogRepository, familySecurityUtil,
                medicineCabinetRepository, cabinetMedicineRepository);
    }

    @Test
    void createMedication_weekly_generatesLogsSevenDaysApart() {
        LocalDate startDate = LocalDate.now().plusDays(1);
        CreateMedicationRequest request = new CreateMedicationRequest();
        request.setStartDate(startDate);
        request.setEndDate(startDate.plusDays(15));
        request.setFrequency(MedicationFrequency.WEEKLY);
        request.setTimeSlots(List.of("08:00"));

        Medication medication = Medication.builder()
                .healthProfile(profile)
                .frequency(MedicationFrequency.WEEKLY)
                .startDate(startDate)
                .endDate(startDate.plusDays(15))
                .timeSlots("08:00")
                .build();
        medication.setId(1L);

        doNothing().when(familySecurityUtil).checkCanWriteHealthProfile(1L);
        when(healthProfileRepository.findById(1L)).thenReturn(Optional.of(profile));
        when(medicationMapper.toEntity(request)).thenReturn(medication);
        when(medicationRepository.save(medication)).thenReturn(medication);
        when(medicationMapper.stringToList("08:00")).thenReturn(List.of("08:00"));

        medicationService.createMedication(1L, request);

        verify(medicationLogRepository).saveAll(logsCaptor.capture());
        List<MedicationLog> generatedLogs = logsCaptor.getValue();
        assertEquals(3, generatedLogs.size());
        assertEquals(7 * 24 * 60 * 60, generatedLogs.get(1).getScheduledTime()
                .getEpochSecond() - generatedLogs.get(0).getScheduledTime().getEpochSecond());
        assertEquals(7 * 24 * 60 * 60, generatedLogs.get(2).getScheduledTime()
                .getEpochSecond() - generatedLogs.get(1).getScheduledTime().getEpochSecond());
    }

    @Test
    void createMedication_openEndedWeekly_generatesThrough90DayHorizon() {
        LocalDate startDate = LocalDate.now().plusDays(1);
        CreateMedicationRequest request = new CreateMedicationRequest();
        request.setStartDate(startDate);
        request.setFrequency(MedicationFrequency.WEEKLY);
        request.setTimeSlots(List.of("08:00"));

        Medication medication = Medication.builder()
                .healthProfile(profile)
                .frequency(MedicationFrequency.WEEKLY)
                .startDate(startDate)
                .endDate(null)
                .timeSlots("08:00")
                .build();
        medication.setId(1L);

        doNothing().when(familySecurityUtil).checkCanWriteHealthProfile(1L);
        when(healthProfileRepository.findById(1L)).thenReturn(Optional.of(profile));
        when(medicationMapper.toEntity(request)).thenReturn(medication);
        when(medicationRepository.save(medication)).thenReturn(medication);
        when(medicationMapper.stringToList("08:00")).thenReturn(List.of("08:00"));

        medicationService.createMedication(1L, request);

        verify(medicationLogRepository).saveAll(logsCaptor.capture());
        List<MedicationLog> generatedLogs = logsCaptor.getValue();
        assertEquals(13, generatedLogs.size());
        assertEquals(12L * 7 * 24 * 60 * 60,
                generatedLogs.get(generatedLogs.size() - 1).getScheduledTime().getEpochSecond()
                        - generatedLogs.get(0).getScheduledTime().getEpochSecond());
    }

    @Test
    void createMedication_rejectsUnsupportedSpecificDaysWithoutMutation() {
        CreateMedicationRequest request = new CreateMedicationRequest();
        request.setStartDate(LocalDate.now());
        request.setFrequency(MedicationFrequency.SPECIFIC_DAYS);
        request.setTimeSlots(List.of("08:00"));

        doNothing().when(familySecurityUtil).checkCanWriteHealthProfile(1L);
        when(healthProfileRepository.findById(1L)).thenReturn(Optional.of(profile));

        assertThrows(com.medicare.backend.core.exception.BadRequestException.class,
                () -> medicationService.createMedication(1L, request));

        verify(medicationRepository, never()).save(any());
        verifyNoInteractions(medicationLogRepository);
    }

    @Test
    void createMedication_rejectsUnsupportedCustomFrequencyWithoutMutation() {
        CreateMedicationRequest request = new CreateMedicationRequest();
        request.setStartDate(LocalDate.now());
        request.setFrequency(MedicationFrequency.CUSTOM);
        request.setTimeSlots(List.of("08:00"));

        doNothing().when(familySecurityUtil).checkCanWriteHealthProfile(1L);
        when(healthProfileRepository.findById(1L)).thenReturn(Optional.of(profile));

        assertThrows(com.medicare.backend.core.exception.BadRequestException.class,
                () -> medicationService.createMedication(1L, request));

        verify(medicationRepository, never()).save(any());
        verifyNoInteractions(medicationLogRepository);
    }

    @Test
    void updateMedication_rejectsUnsupportedSpecificDaysBeforeSave() {
        UpdateMedicationRequest request = new UpdateMedicationRequest();
        request.setFrequency(MedicationFrequency.SPECIFIC_DAYS);
        Medication existingMedication = Medication.builder()
                .healthProfile(profile)
                .frequency(MedicationFrequency.DAILY)
                .startDate(LocalDate.now())
                .timeSlots("08:00")
                .build();
        existingMedication.setId(1L);

        when(medicationRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(existingMedication));
        doNothing().when(familySecurityUtil).checkCanWriteHealthProfile(1L);

        assertThrows(com.medicare.backend.core.exception.BadRequestException.class,
                () -> medicationService.updateMedication(1L, request));

        verify(medicationRepository, never()).save(any());
    }

    @Test
    void updateMedication_existingUnsupportedFrequencyFailsClosedBeforeSave() {
        UpdateMedicationRequest request = new UpdateMedicationRequest();
        request.setTimesPerDay(2);
        Medication existingMedication = Medication.builder()
                .healthProfile(profile)
                .frequency(MedicationFrequency.SPECIFIC_DAYS)
                .startDate(LocalDate.now())
                .timeSlots("08:00")
                .build();
        existingMedication.setId(1L);

        when(medicationRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(existingMedication));
        doNothing().when(familySecurityUtil).checkCanWriteHealthProfile(1L);

        assertThrows(com.medicare.backend.core.exception.BadRequestException.class,
                () -> medicationService.updateMedication(1L, request));

        verify(medicationRepository, never()).save(any());
        verifyNoInteractions(medicationLogRepository);
    }

    @Test
    void checkInMedicationLog_takenToSkippedRestoresCabinetStockFromSnapshot() {
        Family family = Family.builder().build();
        family.setId(9L);
        profile.setFamily(family);
        Medication medication = Medication.builder()
                .healthProfile(profile)
                .medicineName("Paracetamol")
                .dosage("2 viên")
                .doseQuantity(new java.math.BigDecimal("2.000"))
                .doseUnit(com.medicare.backend.features.medication.enums.MedicineUnit.TABLET)
                .build();
        MedicationLog log = MedicationLog.builder()
                .medication(medication)
                .status(com.medicare.backend.features.medication.enums.MedicationLogStatus.TAKEN)
                .stockCabinetMedicineId(42L)
                .stockDeductedQuantity(new java.math.BigDecimal("2.000"))
                .stockDeductedUnit(com.medicare.backend.features.medication.enums.MedicineUnit.TABLET)
                .build();
        MedicineCabinet cabinet = MedicineCabinet.builder().family(family).build();
        CabinetMedicine cabinetMedicine = CabinetMedicine.builder()
                .cabinet(cabinet)
                .medicineName("Paracetamol")
                .quantity(new java.math.BigDecimal("3.000"))
                .inventoryUnit(com.medicare.backend.features.medication.enums.MedicineUnit.TABLET)
                .build();
        cabinetMedicine.setId(42L);

        CheckInMedicationRequest request = CheckInMedicationRequest.builder()
                .status(com.medicare.backend.features.medication.enums.MedicationLogStatus.SKIPPED)
                .build();
        when(medicationLogRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(log));
        when(cabinetMedicineRepository.findByIdForUpdate(42L)).thenReturn(Optional.of(cabinetMedicine));

        medicationService.checkInMedicationLog(1L, request);

        assertEquals(new java.math.BigDecimal("5.000"), cabinetMedicine.getQuantity());
        assertEquals(com.medicare.backend.features.medication.enums.MedicationLogStatus.SKIPPED, log.getStatus());
        org.junit.jupiter.api.Assertions.assertNull(log.getStockCabinetMedicineId());
        org.junit.jupiter.api.Assertions.assertNull(log.getStockDeductedQuantity());
        org.junit.jupiter.api.Assertions.assertNull(log.getStockDeductedUnit());
        verify(cabinetMedicineRepository).save(cabinetMedicine);
        verify(medicationLogRepository).save(log);
    }

    @Test
    void checkInMedicationLog_halfTabletExactDeductionAndReversal() {
        Family family = Family.builder().build();
        family.setId(9L);
        profile.setFamily(family);
        Medication medication = Medication.builder()
                .healthProfile(profile)
                .medicineName("Aspirin")
                .doseQuantity(new java.math.BigDecimal("0.5"))
                .doseUnit(com.medicare.backend.features.medication.enums.MedicineUnit.TABLET)
                .build();
        MedicationLog log = MedicationLog.builder()
                .medication(medication)
                .status(com.medicare.backend.features.medication.enums.MedicationLogStatus.PENDING)
                .build();
        log.setId(101L);

        MedicineCabinet cabinet = MedicineCabinet.builder().family(family).build();
        cabinet.setId(201L);
        CabinetMedicine cabinetMedicine = CabinetMedicine.builder()
                .cabinet(cabinet)
                .medicineName("Aspirin")
                .quantity(new java.math.BigDecimal("10.000"))
                .inventoryUnit(com.medicare.backend.features.medication.enums.MedicineUnit.TABLET)
                .build();
        cabinetMedicine.setId(301L);

        when(medicationLogRepository.findByIdForUpdate(101L)).thenReturn(Optional.of(log));
        when(medicineCabinetRepository.findByFamilyId(9L)).thenReturn(Optional.of(cabinet));
        when(cabinetMedicineRepository.findByCabinetIdAndMedicineNameIgnoreCaseForUpdate(201L, "Aspirin"))
                .thenReturn(Optional.of(cabinetMedicine));

        // 1. Check in TAKEN -> Deduct 0.5 TABLET
        medicationService.checkInMedicationLog(101L, CheckInMedicationRequest.builder()
                .status(com.medicare.backend.features.medication.enums.MedicationLogStatus.TAKEN)
                .build());

        assertEquals(new java.math.BigDecimal("9.500"), cabinetMedicine.getQuantity());
        assertEquals(301L, log.getStockCabinetMedicineId());
        assertEquals(new java.math.BigDecimal("0.5"), log.getStockDeductedQuantity());
        assertEquals(com.medicare.backend.features.medication.enums.MedicineUnit.TABLET, log.getStockDeductedUnit());

        // 2. Check in SKIPPED -> Reversal restores 0.5 TABLET
        when(cabinetMedicineRepository.findByIdForUpdate(301L)).thenReturn(Optional.of(cabinetMedicine));
        medicationService.checkInMedicationLog(101L, CheckInMedicationRequest.builder()
                .status(com.medicare.backend.features.medication.enums.MedicationLogStatus.SKIPPED)
                .build());

        assertEquals(new java.math.BigDecimal("10.000"), cabinetMedicine.getQuantity());
        org.junit.jupiter.api.Assertions.assertNull(log.getStockCabinetMedicineId());
        org.junit.jupiter.api.Assertions.assertNull(log.getStockDeductedQuantity());
        org.junit.jupiter.api.Assertions.assertNull(log.getStockDeductedUnit());
    }

    @Test
    void checkInMedicationLog_twoPointFiveMlExactDeductionAndReversal() {
        Family family = Family.builder().build();
        family.setId(9L);
        profile.setFamily(family);
        Medication medication = Medication.builder()
                .healthProfile(profile)
                .medicineName("Cough Syrup")
                .doseQuantity(new java.math.BigDecimal("2.500"))
                .doseUnit(com.medicare.backend.features.medication.enums.MedicineUnit.ML)
                .build();
        MedicationLog log = MedicationLog.builder()
                .medication(medication)
                .status(com.medicare.backend.features.medication.enums.MedicationLogStatus.PENDING)
                .build();
        log.setId(102L);

        MedicineCabinet cabinet = MedicineCabinet.builder().family(family).build();
        cabinet.setId(202L);
        CabinetMedicine cabinetMedicine = CabinetMedicine.builder()
                .cabinet(cabinet)
                .medicineName("Cough Syrup")
                .quantity(new java.math.BigDecimal("100.000"))
                .inventoryUnit(com.medicare.backend.features.medication.enums.MedicineUnit.ML)
                .build();
        cabinetMedicine.setId(302L);

        when(medicationLogRepository.findByIdForUpdate(102L)).thenReturn(Optional.of(log));
        when(medicineCabinetRepository.findByFamilyId(9L)).thenReturn(Optional.of(cabinet));
        when(cabinetMedicineRepository.findByCabinetIdAndMedicineNameIgnoreCaseForUpdate(202L, "Cough Syrup"))
                .thenReturn(Optional.of(cabinetMedicine));

        // Deduct 2.5 ML
        medicationService.checkInMedicationLog(102L, CheckInMedicationRequest.builder()
                .status(com.medicare.backend.features.medication.enums.MedicationLogStatus.TAKEN)
                .build());

        assertEquals(new java.math.BigDecimal("97.500"), cabinetMedicine.getQuantity());
        assertEquals(302L, log.getStockCabinetMedicineId());
        assertEquals(new java.math.BigDecimal("2.500"), log.getStockDeductedQuantity());
        assertEquals(com.medicare.backend.features.medication.enums.MedicineUnit.ML, log.getStockDeductedUnit());

        // Reverse to PENDING
        when(cabinetMedicineRepository.findByIdForUpdate(302L)).thenReturn(Optional.of(cabinetMedicine));
        medicationService.checkInMedicationLog(102L, CheckInMedicationRequest.builder()
                .status(com.medicare.backend.features.medication.enums.MedicationLogStatus.PENDING)
                .build());

        assertEquals(new java.math.BigDecimal("100.000"), cabinetMedicine.getQuantity());
        org.junit.jupiter.api.Assertions.assertNull(log.getStockCabinetMedicineId());
    }

    @Test
    void checkInMedicationLog_puffExactDeductionAndReversal() {
        Family family = Family.builder().build();
        family.setId(9L);
        profile.setFamily(family);
        Medication medication = Medication.builder()
                .healthProfile(profile)
                .medicineName("Ventolin")
                .doseQuantity(new java.math.BigDecimal("2.000"))
                .doseUnit(com.medicare.backend.features.medication.enums.MedicineUnit.PUFF)
                .build();
        MedicationLog log = MedicationLog.builder()
                .medication(medication)
                .status(com.medicare.backend.features.medication.enums.MedicationLogStatus.PENDING)
                .build();
        log.setId(103L);

        MedicineCabinet cabinet = MedicineCabinet.builder().family(family).build();
        cabinet.setId(203L);
        CabinetMedicine cabinetMedicine = CabinetMedicine.builder()
                .cabinet(cabinet)
                .medicineName("Ventolin")
                .quantity(new java.math.BigDecimal("200.000"))
                .inventoryUnit(com.medicare.backend.features.medication.enums.MedicineUnit.PUFF)
                .build();
        cabinetMedicine.setId(303L);

        when(medicationLogRepository.findByIdForUpdate(103L)).thenReturn(Optional.of(log));
        when(medicineCabinetRepository.findByFamilyId(9L)).thenReturn(Optional.of(cabinet));
        when(cabinetMedicineRepository.findByCabinetIdAndMedicineNameIgnoreCaseForUpdate(203L, "Ventolin"))
                .thenReturn(Optional.of(cabinetMedicine));

        // Deduct 2 PUFF
        medicationService.checkInMedicationLog(103L, CheckInMedicationRequest.builder()
                .status(com.medicare.backend.features.medication.enums.MedicationLogStatus.TAKEN)
                .build());

        assertEquals(new java.math.BigDecimal("198.000"), cabinetMedicine.getQuantity());
        assertEquals(303L, log.getStockCabinetMedicineId());

        // Reversal
        when(cabinetMedicineRepository.findByIdForUpdate(303L)).thenReturn(Optional.of(cabinetMedicine));
        medicationService.checkInMedicationLog(103L, CheckInMedicationRequest.builder()
                .status(com.medicare.backend.features.medication.enums.MedicationLogStatus.MISSED)
                .build());

        assertEquals(new java.math.BigDecimal("200.000"), cabinetMedicine.getQuantity());
        org.junit.jupiter.api.Assertions.assertNull(log.getStockCabinetMedicineId());
    }

    @Test
    void checkInMedicationLog_unitMismatchMarksTakenWithoutStockMutation() {
        Family family = Family.builder().build();
        family.setId(9L);
        profile.setFamily(family);
        Medication medication = Medication.builder()
                .healthProfile(profile)
                .medicineName("Paracetamol")
                .doseQuantity(new java.math.BigDecimal("1.000"))
                .doseUnit(com.medicare.backend.features.medication.enums.MedicineUnit.TABLET)
                .build();
        MedicationLog log = MedicationLog.builder()
                .medication(medication)
                .status(com.medicare.backend.features.medication.enums.MedicationLogStatus.PENDING)
                .build();

        MedicineCabinet cabinet = MedicineCabinet.builder().family(family).build();
        cabinet.setId(204L);
        CabinetMedicine cabinetMedicine = CabinetMedicine.builder()
                .cabinet(cabinet)
                .medicineName("Paracetamol")
                .quantity(new java.math.BigDecimal("10.000"))
                .inventoryUnit(com.medicare.backend.features.medication.enums.MedicineUnit.ML) // Mismatch
                .build();

        when(medicationLogRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(log));
        when(medicineCabinetRepository.findByFamilyId(9L)).thenReturn(Optional.of(cabinet));
        when(cabinetMedicineRepository.findByCabinetIdAndMedicineNameIgnoreCaseForUpdate(204L, "Paracetamol"))
                .thenReturn(Optional.of(cabinetMedicine));

        medicationService.checkInMedicationLog(1L, CheckInMedicationRequest.builder()
                .status(com.medicare.backend.features.medication.enums.MedicationLogStatus.TAKEN)
                .build());

        assertEquals(com.medicare.backend.features.medication.enums.MedicationLogStatus.TAKEN, log.getStatus());
        assertEquals(new java.math.BigDecimal("10.000"), cabinetMedicine.getQuantity());
        org.junit.jupiter.api.Assertions.assertNull(log.getStockCabinetMedicineId());
        verify(cabinetMedicineRepository, never()).save(cabinetMedicine);
    }

    @Test
    void checkInMedicationLog_missingTypedLegacy500mgMarksTakenWithoutStockMutation() {
        Family family = Family.builder().build();
        family.setId(9L);
        profile.setFamily(family);
        Medication medication = Medication.builder()
                .healthProfile(profile)
                .medicineName("Paracetamol")
                .dosage("500mg")
                .doseQuantity(null)
                .doseUnit(null)
                .build();
        MedicationLog log = MedicationLog.builder()
                .medication(medication)
                .status(com.medicare.backend.features.medication.enums.MedicationLogStatus.PENDING)
                .build();

        when(medicationLogRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(log));

        medicationService.checkInMedicationLog(1L, CheckInMedicationRequest.builder()
                .status(com.medicare.backend.features.medication.enums.MedicationLogStatus.TAKEN)
                .build());

        assertEquals(com.medicare.backend.features.medication.enums.MedicationLogStatus.TAKEN, log.getStatus());
        org.junit.jupiter.api.Assertions.assertNull(log.getStockCabinetMedicineId());
        verifyNoInteractions(medicineCabinetRepository, cabinetMedicineRepository);
    }

    @Test
    void checkInMedicationLog_insufficientStockMarksTakenWithoutStockMutation() {
        Family family = Family.builder().build();
        family.setId(9L);
        profile.setFamily(family);
        Medication medication = Medication.builder()
                .healthProfile(profile)
                .medicineName("Amoxicillin")
                .doseQuantity(new java.math.BigDecimal("2.000"))
                .doseUnit(com.medicare.backend.features.medication.enums.MedicineUnit.CAPSULE)
                .build();
        MedicationLog log = MedicationLog.builder()
                .medication(medication)
                .status(com.medicare.backend.features.medication.enums.MedicationLogStatus.PENDING)
                .build();

        MedicineCabinet cabinet = MedicineCabinet.builder().family(family).build();
        cabinet.setId(205L);
        CabinetMedicine cabinetMedicine = CabinetMedicine.builder()
                .cabinet(cabinet)
                .medicineName("Amoxicillin")
                .quantity(new java.math.BigDecimal("1.000")) // Less than 2
                .inventoryUnit(com.medicare.backend.features.medication.enums.MedicineUnit.CAPSULE)
                .build();

        when(medicationLogRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(log));
        when(medicineCabinetRepository.findByFamilyId(9L)).thenReturn(Optional.of(cabinet));
        when(cabinetMedicineRepository.findByCabinetIdAndMedicineNameIgnoreCaseForUpdate(205L, "Amoxicillin"))
                .thenReturn(Optional.of(cabinetMedicine));

        medicationService.checkInMedicationLog(1L, CheckInMedicationRequest.builder()
                .status(com.medicare.backend.features.medication.enums.MedicationLogStatus.TAKEN)
                .build());

        assertEquals(com.medicare.backend.features.medication.enums.MedicationLogStatus.TAKEN, log.getStatus());
        assertEquals(new java.math.BigDecimal("1.000"), cabinetMedicine.getQuantity());
        org.junit.jupiter.api.Assertions.assertNull(log.getStockCabinetMedicineId());
        verify(cabinetMedicineRepository, never()).save(cabinetMedicine);
    }

    @Test
    void checkInMedicationLog_duplicateTakenIsIdempotent() {
        Medication medication = Medication.builder()
                .healthProfile(profile)
                .medicineName("Paracetamol")
                .doseQuantity(new java.math.BigDecimal("1.000"))
                .doseUnit(com.medicare.backend.features.medication.enums.MedicineUnit.TABLET)
                .build();
        MedicationLog log = MedicationLog.builder()
                .medication(medication)
                .status(com.medicare.backend.features.medication.enums.MedicationLogStatus.TAKEN)
                .stockCabinetMedicineId(42L)
                .stockDeductedQuantity(new java.math.BigDecimal("1.000"))
                .stockDeductedUnit(com.medicare.backend.features.medication.enums.MedicineUnit.TABLET)
                .build();

        when(medicationLogRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(log));

        medicationService.checkInMedicationLog(1L, CheckInMedicationRequest.builder()
                .status(com.medicare.backend.features.medication.enums.MedicationLogStatus.TAKEN)
                .build());

        verify(medicationLogRepository, never()).save(any());
        verifyNoInteractions(medicineCabinetRepository, cabinetMedicineRepository);
    }

    @Test
    void checkInMedicationLog_snapshotReversalRestoresOriginalQuantityEvenIfMedicationDoseChanged() {
        Family family = Family.builder().build();
        family.setId(9L);
        profile.setFamily(family);
        // Medication dose changed to 5.000 TABLET after log was taken
        Medication medication = Medication.builder()
                .healthProfile(profile)
                .medicineName("Paracetamol")
                .doseQuantity(new java.math.BigDecimal("5.000"))
                .doseUnit(com.medicare.backend.features.medication.enums.MedicineUnit.TABLET)
                .build();
        MedicationLog log = MedicationLog.builder()
                .medication(medication)
                .status(com.medicare.backend.features.medication.enums.MedicationLogStatus.TAKEN)
                .stockCabinetMedicineId(99L)
                .stockDeductedQuantity(new java.math.BigDecimal("1.000")) // snapshot was 1
                .stockDeductedUnit(com.medicare.backend.features.medication.enums.MedicineUnit.TABLET)
                .build();

        MedicineCabinet cabinet = MedicineCabinet.builder().family(family).build();
        CabinetMedicine cabinetMedicine = CabinetMedicine.builder()
                .cabinet(cabinet)
                .medicineName("Paracetamol")
                .quantity(new java.math.BigDecimal("9.000"))
                .inventoryUnit(com.medicare.backend.features.medication.enums.MedicineUnit.TABLET)
                .build();
        cabinetMedicine.setId(99L);

        when(medicationLogRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(log));
        when(cabinetMedicineRepository.findByIdForUpdate(99L)).thenReturn(Optional.of(cabinetMedicine));

        medicationService.checkInMedicationLog(1L, CheckInMedicationRequest.builder()
                .status(com.medicare.backend.features.medication.enums.MedicationLogStatus.SKIPPED)
                .build());

        // Restores snapshot 1.000, so 9 + 1 = 10 (NOT 9 + 5 = 14)
        assertEquals(new java.math.BigDecimal("10.000"), cabinetMedicine.getQuantity());
        org.junit.jupiter.api.Assertions.assertNull(log.getStockCabinetMedicineId());
        verify(cabinetMedicineRepository).save(cabinetMedicine);
    }

    @Test
    void checkInMedicationLog_reversalFailsClosedWhenCabinetMedicineDeleted() {
        Medication medication = Medication.builder()
                .healthProfile(profile)
                .medicineName("Paracetamol")
                .build();
        MedicationLog log = MedicationLog.builder()
                .medication(medication)
                .status(com.medicare.backend.features.medication.enums.MedicationLogStatus.TAKEN)
                .stockCabinetMedicineId(999L)
                .stockDeductedQuantity(new java.math.BigDecimal("1.000"))
                .stockDeductedUnit(com.medicare.backend.features.medication.enums.MedicineUnit.TABLET)
                .build();

        when(medicationLogRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(log));
        when(cabinetMedicineRepository.findByIdForUpdate(999L)).thenReturn(Optional.empty());

        BadRequestException exception = assertThrows(BadRequestException.class,
                () -> medicationService.checkInMedicationLog(1L, CheckInMedicationRequest.builder()
                        .status(com.medicare.backend.features.medication.enums.MedicationLogStatus.SKIPPED)
                        .build()));

        assertEquals("Không thể hoàn trả thuốc do dữ liệu kho không còn nhất quán", exception.getMessage());
        org.junit.jupiter.api.Assertions.assertFalse(exception.getMessage().contains("999"));
        verify(medicationLogRepository, never()).save(any());
    }

    @Test
    void checkInMedicationLog_reversalFailsClosedWhenCabinetMedicineUnitMismatchesSnapshot() {
        Medication medication = Medication.builder()
                .healthProfile(profile)
                .medicineName("Paracetamol")
                .build();
        MedicationLog log = MedicationLog.builder()
                .medication(medication)
                .status(com.medicare.backend.features.medication.enums.MedicationLogStatus.TAKEN)
                .stockCabinetMedicineId(999L)
                .stockDeductedQuantity(new java.math.BigDecimal("1.000"))
                .stockDeductedUnit(com.medicare.backend.features.medication.enums.MedicineUnit.TABLET)
                .build();

        CabinetMedicine cabinetMedicine = CabinetMedicine.builder()
                .medicineName("Paracetamol")
                .quantity(new java.math.BigDecimal("5.000"))
                .inventoryUnit(com.medicare.backend.features.medication.enums.MedicineUnit.ML) // mismatched
                .build();
        cabinetMedicine.setId(999L);

        when(medicationLogRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(log));
        when(cabinetMedicineRepository.findByIdForUpdate(999L)).thenReturn(Optional.of(cabinetMedicine));

        BadRequestException exception = assertThrows(BadRequestException.class,
                () -> medicationService.checkInMedicationLog(1L, CheckInMedicationRequest.builder()
                        .status(com.medicare.backend.features.medication.enums.MedicationLogStatus.SKIPPED)
                        .build()));

        assertEquals("Không thể hoàn trả thuốc do đơn vị tồn kho không khớp với dữ liệu đã ghi nhận", exception.getMessage());
        org.junit.jupiter.api.Assertions.assertFalse(exception.getMessage().contains("ML"));
        org.junit.jupiter.api.Assertions.assertFalse(exception.getMessage().contains("TABLET"));
        verify(cabinetMedicineRepository, never()).save(any());
    }

    @Test
    void createMedication_rejectsUnpairedDoseQuantity() {
        CreateMedicationRequest request = new CreateMedicationRequest();
        request.setStartDate(LocalDate.now());
        request.setFrequency(MedicationFrequency.DAILY);
        request.setDoseQuantity(new java.math.BigDecimal("1.0"));
        request.setDoseUnit(null); // unpaired

        doNothing().when(familySecurityUtil).checkCanWriteHealthProfile(1L);
        when(healthProfileRepository.findById(1L)).thenReturn(Optional.of(profile));

        assertThrows(com.medicare.backend.core.exception.BadRequestException.class,
                () -> medicationService.createMedication(1L, request));

        verify(medicationRepository, never()).save(any());
    }

    @Test
    void createMedication_rejectsNegativeDoseQuantity() {
        CreateMedicationRequest request = new CreateMedicationRequest();
        request.setStartDate(LocalDate.now());
        request.setFrequency(MedicationFrequency.DAILY);
        request.setDoseQuantity(new java.math.BigDecimal("-1.0"));
        request.setDoseUnit(com.medicare.backend.features.medication.enums.MedicineUnit.TABLET);

        doNothing().when(familySecurityUtil).checkCanWriteHealthProfile(1L);
        when(healthProfileRepository.findById(1L)).thenReturn(Optional.of(profile));

        assertThrows(com.medicare.backend.core.exception.BadRequestException.class,
                () -> medicationService.createMedication(1L, request));

        verify(medicationRepository, never()).save(any());
    }

    @Test
    void createMedication_rejectsDoseQuantityWithMoreThanThreeDecimals() {
        CreateMedicationRequest request = new CreateMedicationRequest();
        request.setStartDate(LocalDate.now());
        request.setFrequency(MedicationFrequency.DAILY);
        request.setDoseQuantity(new java.math.BigDecimal("1.2345"));
        request.setDoseUnit(com.medicare.backend.features.medication.enums.MedicineUnit.TABLET);

        doNothing().when(familySecurityUtil).checkCanWriteHealthProfile(1L);
        when(healthProfileRepository.findById(1L)).thenReturn(Optional.of(profile));

        assertThrows(com.medicare.backend.core.exception.BadRequestException.class,
                () -> medicationService.createMedication(1L, request));

        verify(medicationRepository, never()).save(any());
    }

    @Test
    void createMedication_rejectsDoseQuantityAboveDatabasePrecision() {
        CreateMedicationRequest request = new CreateMedicationRequest();
        request.setStartDate(LocalDate.now());
        request.setFrequency(MedicationFrequency.DAILY);
        request.setDoseQuantity(new java.math.BigDecimal("1000000000.000"));
        request.setDoseUnit(com.medicare.backend.features.medication.enums.MedicineUnit.TABLET);

        doNothing().when(familySecurityUtil).checkCanWriteHealthProfile(1L);
        when(healthProfileRepository.findById(1L)).thenReturn(Optional.of(profile));

        assertThrows(com.medicare.backend.core.exception.BadRequestException.class,
                () -> medicationService.createMedication(1L, request));

        verify(medicationRepository, never()).save(any());
    }

    @Test
    void checkInMedicationLog_completedMedicationRejectsStatusChangeBeforeStockMutation() {
        Medication medication = Medication.builder()
                .healthProfile(profile)
                .status(MedicationStatus.COMPLETED)
                .build();
        MedicationLog log = MedicationLog.builder()
                .medication(medication)
                .status(com.medicare.backend.features.medication.enums.MedicationLogStatus.PENDING)
                .build();
        CheckInMedicationRequest request = CheckInMedicationRequest.builder()
                .status(com.medicare.backend.features.medication.enums.MedicationLogStatus.TAKEN)
                .build();
        when(medicationLogRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(log));

        assertThrows(com.medicare.backend.core.exception.BadRequestException.class,
                () -> medicationService.checkInMedicationLog(1L, request));

        verify(medicationLogRepository, never()).save(any());
        verifyNoInteractions(medicineCabinetRepository, cabinetMedicineRepository);
    }

    @Test
    void checkInMedicationLog_completedMedicationAllowsNotesWithoutStatusMutation() {
        Medication medication = Medication.builder()
                .healthProfile(profile)
                .status(MedicationStatus.COMPLETED)
                .build();
        MedicationLog log = MedicationLog.builder()
                .medication(medication)
                .status(com.medicare.backend.features.medication.enums.MedicationLogStatus.PENDING)
                .build();
        CheckInMedicationRequest request = CheckInMedicationRequest.builder()
                .status(com.medicare.backend.features.medication.enums.MedicationLogStatus.PENDING)
                .notes("Bổ sung ghi chú lịch sử")
                .build();
        when(medicationLogRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(log));

        medicationService.checkInMedicationLog(1L, request);

        assertEquals("Bổ sung ghi chú lịch sử", log.getNotes());
        assertEquals(com.medicare.backend.features.medication.enums.MedicationLogStatus.PENDING, log.getStatus());
        verify(medicationLogRepository).save(log);
        verifyNoInteractions(medicineCabinetRepository, cabinetMedicineRepository);
    }

    @Test
    void newMedicationLogAndCabinetMedicine_defaultVersionsToZeroForOptimisticLocking() {
        assertEquals(0L, new MedicationLog().getVersion());
        assertEquals(0L, new CabinetMedicine().getVersion());
    }

    @Test
    void newMedication_defaultsVersionToZeroForOptimisticLocking() {
        assertEquals(0L, new Medication().getVersion());
    }

    @Test
    void createMedication_everyOtherDay_pastStartDate_alignsFirstLogToCadence() {
        ZoneId zone = ZoneId.of("Asia/Ho_Chi_Minh");
        LocalDate today = LocalDate.now(zone);
        LocalDate startDate = today.minusDays(5);

        CreateMedicationRequest request = new CreateMedicationRequest();
        request.setStartDate(startDate);
        request.setFrequency(MedicationFrequency.EVERY_OTHER_DAY);
        request.setTimeSlots(List.of("23:59"));

        Medication medication = Medication.builder()
                .healthProfile(profile)
                .frequency(MedicationFrequency.EVERY_OTHER_DAY)
                .startDate(startDate)
                .timeSlots("23:59")
                .build();
        medication.setId(1L);

        doNothing().when(familySecurityUtil).checkCanWriteHealthProfile(1L);
        when(healthProfileRepository.findById(1L)).thenReturn(Optional.of(profile));
        when(medicationMapper.toEntity(request)).thenReturn(medication);
        when(medicationRepository.save(medication)).thenReturn(medication);
        when(medicationMapper.stringToList("23:59")).thenReturn(List.of("23:59"));

        medicationService.createMedication(1L, request);

        verify(medicationLogRepository).saveAll(logsCaptor.capture());
        List<MedicationLog> generatedLogs = logsCaptor.getValue();
        assertTrue(!generatedLogs.isEmpty());

        LocalDate firstLogDate = generatedLogs.get(0).getScheduledTime().atZone(zone).toLocalDate();
        assertEquals(today.plusDays(1), firstLogDate);

        LocalDate secondLogDate = generatedLogs.get(1).getScheduledTime().atZone(zone).toLocalDate();
        assertEquals(today.plusDays(3), secondLogDate);
    }

    @Test
    void createMedication_everyOtherDay_pastStartDateLandingOnToday_alignsFirstLogToToday() {
        ZoneId zone = ZoneId.of("Asia/Ho_Chi_Minh");
        LocalDate today = LocalDate.now(zone);
        LocalDate startDate = today.minusDays(4);

        CreateMedicationRequest request = new CreateMedicationRequest();
        request.setStartDate(startDate);
        request.setFrequency(MedicationFrequency.EVERY_OTHER_DAY);
        request.setTimeSlots(List.of("23:59"));

        Medication medication = Medication.builder()
                .healthProfile(profile)
                .frequency(MedicationFrequency.EVERY_OTHER_DAY)
                .startDate(startDate)
                .timeSlots("23:59")
                .build();
        medication.setId(1L);

        doNothing().when(familySecurityUtil).checkCanWriteHealthProfile(1L);
        when(healthProfileRepository.findById(1L)).thenReturn(Optional.of(profile));
        when(medicationMapper.toEntity(request)).thenReturn(medication);
        when(medicationRepository.save(medication)).thenReturn(medication);
        when(medicationMapper.stringToList("23:59")).thenReturn(List.of("23:59"));

        medicationService.createMedication(1L, request);

        verify(medicationLogRepository).saveAll(logsCaptor.capture());
        List<MedicationLog> generatedLogs = logsCaptor.getValue();
        assertTrue(!generatedLogs.isEmpty());

        LocalDate firstLogDate = generatedLogs.get(0).getScheduledTime().atZone(zone).toLocalDate();
        assertEquals(today, firstLogDate);

        LocalDate secondLogDate = generatedLogs.get(1).getScheduledTime().atZone(zone).toLocalDate();
        assertEquals(today.plusDays(2), secondLogDate);
    }

    @Test
    void createMedication_weekly_pastStartDate_alignsFirstLogToCadence() {
        ZoneId zone = ZoneId.of("Asia/Ho_Chi_Minh");
        LocalDate today = LocalDate.now(zone);
        LocalDate startDate = today.minusDays(10);

        CreateMedicationRequest request = new CreateMedicationRequest();
        request.setStartDate(startDate);
        request.setFrequency(MedicationFrequency.WEEKLY);
        request.setTimeSlots(List.of("23:59"));

        Medication medication = Medication.builder()
                .healthProfile(profile)
                .frequency(MedicationFrequency.WEEKLY)
                .startDate(startDate)
                .timeSlots("23:59")
                .build();
        medication.setId(1L);

        doNothing().when(familySecurityUtil).checkCanWriteHealthProfile(1L);
        when(healthProfileRepository.findById(1L)).thenReturn(Optional.of(profile));
        when(medicationMapper.toEntity(request)).thenReturn(medication);
        when(medicationRepository.save(medication)).thenReturn(medication);
        when(medicationMapper.stringToList("23:59")).thenReturn(List.of("23:59"));

        medicationService.createMedication(1L, request);

        verify(medicationLogRepository).saveAll(logsCaptor.capture());
        List<MedicationLog> generatedLogs = logsCaptor.getValue();
        assertTrue(!generatedLogs.isEmpty());

        LocalDate firstLogDate = generatedLogs.get(0).getScheduledTime().atZone(zone).toLocalDate();
        assertEquals(today.plusDays(4), firstLogDate);

        LocalDate secondLogDate = generatedLogs.get(1).getScheduledTime().atZone(zone).toLocalDate();
        assertEquals(today.plusDays(11), secondLogDate);
    }
    @Test
    void getMedicationsForToday_returnsAllLogStatusesFromBatchQuery() {
        MedicationLog pending = MedicationLog.builder()
                .status(com.medicare.backend.features.medication.enums.MedicationLogStatus.PENDING)
                .build();
        MedicationLog taken = MedicationLog.builder()
                .status(com.medicare.backend.features.medication.enums.MedicationLogStatus.TAKEN)
                .build();
        MedicationLog skipped = MedicationLog.builder()
                .status(com.medicare.backend.features.medication.enums.MedicationLogStatus.SKIPPED)
                .build();

        when(medicationLogRepository.findAllActiveByProfileIdAndScheduledTimeBetween(
                eq(1L), eq(MedicationStatus.ACTIVE), any(Instant.class), any(Instant.class)))
                .thenReturn(List.of(pending, taken, skipped));
        when(medicationMapper.toMedicationLogResponse(any(MedicationLog.class))).thenReturn(null);

        medicationService.getMedicationsForToday(1L);

        ArgumentCaptor<MedicationLog> logCaptor = ArgumentCaptor.forClass(MedicationLog.class);
        verify(medicationMapper, times(3)).toMedicationLogResponse(logCaptor.capture());
        assertEquals(
                List.of(
                        com.medicare.backend.features.medication.enums.MedicationLogStatus.PENDING,
                        com.medicare.backend.features.medication.enums.MedicationLogStatus.TAKEN,
                        com.medicare.backend.features.medication.enums.MedicationLogStatus.SKIPPED),
                logCaptor.getAllValues().stream()
                        .map(MedicationLog::getStatus)
                        .toList());
    }
    @Test
    void maintainOpenEndedMedicationSchedules_regeneratesOnlyRepositorySelectedActiveSchedules() {
        Medication medication = Medication.builder()
                .healthProfile(profile)
                .frequency(MedicationFrequency.DAILY)
                .startDate(LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).plusDays(1))
                .endDate(null)
                .timeSlots("23:59")
                .status(MedicationStatus.ACTIVE)
                .build();
        medication.setId(21L);

        when(medicationRepository.findAllByStatusAndEndDateIsNull(MedicationStatus.ACTIVE))
                .thenReturn(List.of(medication));
        when(medicationMapper.stringToList("23:59")).thenReturn(List.of("23:59"));

        medicationService.maintainOpenEndedMedicationSchedules();

        verify(medicationRepository).findAllByStatusAndEndDateIsNull(MedicationStatus.ACTIVE);
        verify(medicationLogRepository).saveAll(logsCaptor.capture());
        assertTrue(!logsCaptor.getValue().isEmpty());
    }

    @Test
    void createMedication_rejectsInvalidTimeFormat() {
        CreateMedicationRequest request = new CreateMedicationRequest();
        request.setStartDate(LocalDate.now());
        request.setFrequency(MedicationFrequency.DAILY);
        request.setTimeSlots(List.of("8:00"));

        doNothing().when(familySecurityUtil).checkCanWriteHealthProfile(1L);
        when(healthProfileRepository.findById(1L)).thenReturn(Optional.of(profile));

        assertThrows(com.medicare.backend.core.exception.BadRequestException.class,
                () -> medicationService.createMedication(1L, request));

        verify(medicationRepository, never()).save(any());
    }

    @Test
    void createMedication_rejectsDuplicateTimeSlots() {
        CreateMedicationRequest request = new CreateMedicationRequest();
        request.setStartDate(LocalDate.now());
        request.setFrequency(MedicationFrequency.DAILY);
        request.setTimeSlots(List.of("08:00", "08:00"));

        doNothing().when(familySecurityUtil).checkCanWriteHealthProfile(1L);
        when(healthProfileRepository.findById(1L)).thenReturn(Optional.of(profile));

        assertThrows(com.medicare.backend.core.exception.BadRequestException.class,
                () -> medicationService.createMedication(1L, request));

        verify(medicationRepository, never()).save(any());
    }

    @Test
    void createMedication_rejectsFixedFrequencyCountMismatch() {
        CreateMedicationRequest request = new CreateMedicationRequest();
        request.setStartDate(LocalDate.now());
        request.setFrequency(MedicationFrequency.ONCE_DAILY);
        request.setTimesPerDay(2);
        request.setTimeSlots(List.of("08:00", "20:00"));

        doNothing().when(familySecurityUtil).checkCanWriteHealthProfile(1L);
        when(healthProfileRepository.findById(1L)).thenReturn(Optional.of(profile));

        assertThrows(com.medicare.backend.core.exception.BadRequestException.class,
                () -> medicationService.createMedication(1L, request));

        verify(medicationRepository, never()).save(any());
    }

    @Test
    void createMedication_twiceDaily_validSchedule() {
        LocalDate startDate = LocalDate.now().plusDays(1);
        CreateMedicationRequest request = new CreateMedicationRequest();
        request.setStartDate(startDate);
        request.setEndDate(startDate.plusDays(1));
        request.setFrequency(MedicationFrequency.TWICE_DAILY);
        request.setTimesPerDay(2);
        request.setTimeSlots(List.of("08:00", "20:00"));

        Medication medication = Medication.builder()
                .healthProfile(profile)
                .frequency(MedicationFrequency.TWICE_DAILY)
                .timesPerDay(2)
                .startDate(startDate)
                .endDate(startDate.plusDays(1))
                .timeSlots("08:00,20:00")
                .build();
        medication.setId(1L);

        doNothing().when(familySecurityUtil).checkCanWriteHealthProfile(1L);
        when(healthProfileRepository.findById(1L)).thenReturn(Optional.of(profile));
        when(medicationMapper.toEntity(request)).thenReturn(medication);
        when(medicationRepository.save(medication)).thenReturn(medication);
        when(medicationMapper.stringToList("08:00,20:00")).thenReturn(List.of("08:00", "20:00"));

        medicationService.createMedication(1L, request);

        verify(medicationRepository).save(medication);
        verify(medicationLogRepository).saveAll(logsCaptor.capture());
        List<MedicationLog> generatedLogs = logsCaptor.getValue();
        assertEquals(4, generatedLogs.size());
    }

    @Test
    void updateMedication_rejectsScheduleMismatchBeforeSave() {
        Medication medication = Medication.builder()
                .healthProfile(profile)
                .status(MedicationStatus.ACTIVE)
                .frequency(MedicationFrequency.TWICE_DAILY)
                .timesPerDay(2)
                .startDate(LocalDate.now())
                .timeSlots("08:00,20:00")
                .build();
        medication.setId(1L);

        UpdateMedicationRequest request = UpdateMedicationRequest.builder()
                .timesPerDay(3)
                .build();

        when(medicationRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(medication));
        doNothing().when(familySecurityUtil).checkCanWriteHealthProfile(1L);

        assertThrows(com.medicare.backend.core.exception.BadRequestException.class,
                () -> medicationService.updateMedication(1L, request));

        verify(medicationRepository, never()).save(any());
    }

    @Test
    void createMedication_rejectsScheduledFrequencyWithMissingSlots() {
        CreateMedicationRequest request = new CreateMedicationRequest();
        request.setStartDate(LocalDate.now());
        request.setFrequency(MedicationFrequency.DAILY);
        request.setTimeSlots(null);

        doNothing().when(familySecurityUtil).checkCanWriteHealthProfile(1L);
        when(healthProfileRepository.findById(1L)).thenReturn(Optional.of(profile));

        assertThrows(com.medicare.backend.core.exception.BadRequestException.class,
                () -> medicationService.createMedication(1L, request));

        verify(medicationRepository, never()).save(any());
    }

    @Test
    void createMedication_asNeededWithMissingSlots_valid() {
        CreateMedicationRequest request = new CreateMedicationRequest();
        request.setStartDate(LocalDate.now());
        request.setFrequency(MedicationFrequency.AS_NEEDED);
        request.setTimeSlots(null);

        Medication medication = Medication.builder()
                .healthProfile(profile)
                .frequency(MedicationFrequency.AS_NEEDED)
                .startDate(LocalDate.now())
                .build();
        medication.setId(1L);

        doNothing().when(familySecurityUtil).checkCanWriteHealthProfile(1L);
        when(healthProfileRepository.findById(1L)).thenReturn(Optional.of(profile));
        when(medicationMapper.toEntity(request)).thenReturn(medication);
        when(medicationRepository.save(medication)).thenReturn(medication);

        medicationService.createMedication(1L, request);

        verify(medicationRepository).save(medication);
        verify(medicationLogRepository, never()).saveAll(anyList());
    }

    @Test
    void updateMedication_scheduleChangeWithMissingSlots_rejectsBeforeSave() {
        Medication medication = Medication.builder()
                .healthProfile(profile)
                .status(MedicationStatus.ACTIVE)
                .frequency(MedicationFrequency.DAILY)
                .startDate(LocalDate.now())
                .timeSlots("08:00")
                .build();
        medication.setId(1L);

        UpdateMedicationRequest request = UpdateMedicationRequest.builder()
                .timeSlots(List.of())
                .build();

        when(medicationRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(medication));
        doNothing().when(familySecurityUtil).checkCanWriteHealthProfile(1L);

        assertThrows(com.medicare.backend.core.exception.BadRequestException.class,
                () -> medicationService.updateMedication(1L, request));

        verify(medicationRepository, never()).save(any());
    }

    @Test
    void updateMedication_legacyRecordNoSlots_updatesUnrelatedMetadataSuccessfully() {
        Medication medication = Medication.builder()
                .healthProfile(profile)
                .status(MedicationStatus.ACTIVE)
                .frequency(MedicationFrequency.DAILY)
                .startDate(LocalDate.now())
                .timeSlots(null)
                .build();
        medication.setId(1L);

        UpdateMedicationRequest request = UpdateMedicationRequest.builder()
                .medicineName("New Name")
                .notes("Updated notes")
                .build();

        when(medicationRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(medication));
        doNothing().when(familySecurityUtil).checkCanWriteHealthProfile(1L);
        when(medicationRepository.save(medication)).thenReturn(medication);

        medicationService.updateMedication(1L, request);

        assertEquals("New Name", medication.getMedicineName());
        assertEquals("Updated notes", medication.getNotes());
        verify(medicationRepository).save(medication);
    }
}
