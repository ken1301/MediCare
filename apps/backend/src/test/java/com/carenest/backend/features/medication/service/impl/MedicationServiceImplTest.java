package com.carenest.backend.features.medication.service.impl;

import com.carenest.backend.features.family.util.FamilySecurityUtil;
import com.carenest.backend.features.family.entity.Family;
import com.carenest.backend.features.healthprofile.entity.HealthProfile;
import com.carenest.backend.features.healthprofile.repository.HealthProfileRepository;
import com.carenest.backend.features.cabinet.repository.CabinetMedicineRepository;
import com.carenest.backend.features.cabinet.repository.MedicineCabinetRepository;
import com.carenest.backend.features.medication.dto.request.BatchCreateMedicationRequest;
import com.carenest.backend.features.medication.dto.request.CheckInMedicationRequest;
import com.carenest.backend.features.medication.dto.request.CreateMedicationRequest;
import com.carenest.backend.features.medication.dto.request.UpdateMedicationRequest;
import com.carenest.backend.features.medication.entity.Medication;
import com.carenest.backend.features.medication.entity.MedicationLog;
import com.carenest.backend.features.cabinet.entity.CabinetMedicine;
import com.carenest.backend.features.cabinet.entity.MedicineCabinet;
import com.carenest.backend.features.medication.enums.MedicationFrequency;
import com.carenest.backend.features.medication.enums.MedicationStatus;
import com.carenest.backend.features.medication.mapper.MedicationMapper;
import com.carenest.backend.features.medication.repository.MedicationLogRepository;
import com.carenest.backend.features.medication.repository.MedicationRepository;
import com.carenest.backend.features.ocr.dto.response.ParsedMedicationDto;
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
        verify(medicationLogRepository).saveAll(logsCaptor.capture());
        List<MedicationLog> generatedLogs = logsCaptor.getValue();

        // 90-day horizon plus today, with 2 time slots per day.
        // Actual might be slightly less if timeslots for TODAY have already passed.
        // But definitely should not be infinite and should cap around 180 logs.
        assertTrue(generatedLogs.size() <= 182);
        assertTrue(generatedLogs.size() > 178); // Assert the 90-day horizon is working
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

        when(medicationRepository.findById(1L)).thenReturn(Optional.of(existingMedication));
        doNothing().when(familySecurityUtil).checkCanWriteHealthProfile(any());
        when(medicationRepository.save(any())).thenReturn(existingMedication);
        when(medicationMapper.stringToList("08:00")).thenReturn(Arrays.asList("08:00"));

        // Dummy future logs
        MedicationLog futureLog = new MedicationLog();
        futureLog.setStatus(com.carenest.backend.features.medication.enums.MedicationLogStatus.PENDING);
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
    void completeMedication_activeMedicationRunsCompletionSideEffects() {
        Medication medication = Medication.builder()
                .healthProfile(profile)
                .status(MedicationStatus.ACTIVE)
                .build();
        medication.setId(1L);
        when(medicationRepository.findById(1L)).thenReturn(Optional.of(medication));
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
        when(medicationRepository.findById(1L)).thenReturn(Optional.of(medication));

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
        when(medicationRepository.findById(1L)).thenReturn(Optional.of(medication));

        assertThrows(com.carenest.backend.core.exception.BadRequestException.class,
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
        when(medicationRepository.findById(1L)).thenReturn(Optional.of(medication));

        assertThrows(com.carenest.backend.core.exception.BadRequestException.class,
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
        when(medicationRepository.findById(1L)).thenReturn(Optional.of(medication));

        assertThrows(com.carenest.backend.core.exception.BadRequestException.class,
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
        when(medicationRepository.findById(1L)).thenReturn(Optional.of(medication));
        when(medicationRepository.save(medication)).thenReturn(medication);

        medicationService.updateMedication(1L, request);

        assertEquals("Bổ sung ghi chú", medication.getNotes());
        verify(medicationRepository).save(medication);
        verifyNoInteractions(medicationLogRepository);
    }

    @Test
    void getMedicationsForToday_usesBusinessTimezoneWhenJvmIsUtc() {
        TimeZone originalDefault = TimeZone.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"));

            Medication medication = Medication.builder()
                    .status(com.carenest.backend.features.medication.enums.MedicationStatus.ACTIVE)
                    .build();
            medication.setId(10L);
            when(medicationRepository.findAllByHealthProfileId(1L)).thenReturn(List.of(medication));
            when(medicationLogRepository.findAllByMedicationIdAndScheduledTimeBetween(
                    eq(10L), any(Instant.class), any(Instant.class)))
                    .thenReturn(List.of());

            medicationService.getMedicationsForToday(1L);

            ArgumentCaptor<Instant> startCaptor = ArgumentCaptor.forClass(Instant.class);
            ArgumentCaptor<Instant> endCaptor = ArgumentCaptor.forClass(Instant.class);
            verify(medicationLogRepository).findAllByMedicationIdAndScheduledTimeBetween(
                    eq(10L), startCaptor.capture(), endCaptor.capture());

            ZoneId businessZone = ZoneId.of("Asia/Ho_Chi_Minh");
            LocalDate businessDate = LocalDate.now(businessZone);
            assertEquals(businessDate.atStartOfDay(businessZone).toInstant(), startCaptor.getValue());
            assertEquals(businessDate.plusDays(1).atStartOfDay(businessZone).toInstant(), endCaptor.getValue());
        } finally {
            TimeZone.setDefault(originalDefault);
        }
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
        when(medicationLogRepository.existsByMedicationIdAndScheduledTime(eq(1L), any(Instant.class)))
                .thenReturn(false);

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
        when(medicationLogRepository.existsByMedicationIdAndScheduledTime(eq(1L), any(Instant.class)))
                .thenReturn(false);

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

        assertThrows(com.carenest.backend.core.exception.BadRequestException.class,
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

        assertThrows(com.carenest.backend.core.exception.BadRequestException.class,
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

        when(medicationRepository.findById(1L)).thenReturn(Optional.of(existingMedication));
        doNothing().when(familySecurityUtil).checkCanWriteHealthProfile(1L);

        assertThrows(com.carenest.backend.core.exception.BadRequestException.class,
                () -> medicationService.updateMedication(1L, request));

        verify(medicationRepository, never()).save(any());
    }

    @Test
    void createBatchFromOcr_deniesMismatchedFamilyAndProfileBeforeMutation() {
        BatchCreateMedicationRequest request = new BatchCreateMedicationRequest();
        request.setFamilyId(10L);
        request.setHealthProfileId(99L);

        doThrow(new AccessDeniedException("denied"))
                .when(familySecurityUtil).checkHealthProfileBelongsToFamily(99L, 10L);

        assertThrows(AccessDeniedException.class, () -> medicationService.createBatchFromOcr(request));

        verifyNoInteractions(medicineCabinetRepository, cabinetMedicineRepository);
        verify(medicationRepository, never()).save(any());
    }

    @Test
    void createBatchFromOcr_rejectsUnsupportedFrequencyBeforeMutation() {
        BatchCreateMedicationRequest request = new BatchCreateMedicationRequest();
        request.setFamilyId(10L);
        request.setHealthProfileId(1L);
        request.setMedications(List.of(ParsedMedicationDto.builder()
                .medicineName("Test medicine")
                .frequency(MedicationFrequency.SPECIFIC_DAYS)
                .build()));

        when(healthProfileRepository.findById(1L)).thenReturn(Optional.of(profile));

        assertThrows(com.carenest.backend.core.exception.BadRequestException.class,
                () -> medicationService.createBatchFromOcr(request));

        verifyNoInteractions(medicineCabinetRepository, cabinetMedicineRepository);
        verify(medicationRepository, never()).save(any());
        verifyNoInteractions(medicationLogRepository);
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

        when(medicationRepository.findById(1L)).thenReturn(Optional.of(existingMedication));
        doNothing().when(familySecurityUtil).checkCanWriteHealthProfile(1L);

        assertThrows(com.carenest.backend.core.exception.BadRequestException.class,
                () -> medicationService.updateMedication(1L, request));

        verify(medicationRepository, never()).save(any());
        verifyNoInteractions(medicationLogRepository);
    }

    @Test
    void checkInMedicationLog_takenToSkippedRestoresCabinetStock() {
        Family family = Family.builder().build();
        family.setId(9L);
        profile.setFamily(family);
        Medication medication = Medication.builder()
                .healthProfile(profile)
                .medicineName("Paracetamol")
                .dosage("2 viên")
                .build();
        MedicationLog log = MedicationLog.builder()
                .medication(medication)
                .status(com.carenest.backend.features.medication.enums.MedicationLogStatus.TAKEN)
                .build();
        MedicineCabinet cabinet = MedicineCabinet.builder().family(family).build();
        CabinetMedicine cabinetMedicine = CabinetMedicine.builder()
                .cabinet(cabinet)
                .medicineName("Paracetamol")
                .quantity(3)
                .build();
        CheckInMedicationRequest request = CheckInMedicationRequest.builder()
                .status(com.carenest.backend.features.medication.enums.MedicationLogStatus.SKIPPED)
                .build();
        when(medicationLogRepository.findById(1L)).thenReturn(Optional.of(log));
        when(medicineCabinetRepository.findByFamilyId(9L)).thenReturn(Optional.of(cabinet));
        when(cabinetMedicineRepository.findByCabinetIdAndMedicineNameIgnoreCase(any(), eq("Paracetamol")))
                .thenReturn(Optional.of(cabinetMedicine));

        medicationService.checkInMedicationLog(1L, request);

        assertEquals(5, cabinetMedicine.getQuantity());
        assertEquals(com.carenest.backend.features.medication.enums.MedicationLogStatus.SKIPPED, log.getStatus());
        verify(cabinetMedicineRepository).save(cabinetMedicine);
        verify(medicationLogRepository).save(log);
    }

    @Test
    void checkInMedicationLog_completedMedicationRejectsStatusChangeBeforeStockMutation() {
        Medication medication = Medication.builder()
                .healthProfile(profile)
                .status(MedicationStatus.COMPLETED)
                .build();
        MedicationLog log = MedicationLog.builder()
                .medication(medication)
                .status(com.carenest.backend.features.medication.enums.MedicationLogStatus.PENDING)
                .build();
        CheckInMedicationRequest request = CheckInMedicationRequest.builder()
                .status(com.carenest.backend.features.medication.enums.MedicationLogStatus.TAKEN)
                .build();
        when(medicationLogRepository.findById(1L)).thenReturn(Optional.of(log));

        assertThrows(com.carenest.backend.core.exception.BadRequestException.class,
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
                .status(com.carenest.backend.features.medication.enums.MedicationLogStatus.PENDING)
                .build();
        CheckInMedicationRequest request = CheckInMedicationRequest.builder()
                .status(com.carenest.backend.features.medication.enums.MedicationLogStatus.PENDING)
                .notes("Bổ sung ghi chú lịch sử")
                .build();
        when(medicationLogRepository.findById(1L)).thenReturn(Optional.of(log));

        medicationService.checkInMedicationLog(1L, request);

        assertEquals("Bổ sung ghi chú lịch sử", log.getNotes());
        assertEquals(com.carenest.backend.features.medication.enums.MedicationLogStatus.PENDING, log.getStatus());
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
}
