package com.medicare.backend.features.vaccination.service.impl;

import com.medicare.backend.features.family.util.FamilySecurityUtil;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import com.medicare.backend.features.healthprofile.repository.HealthProfileRepository;
import com.medicare.backend.features.vaccination.dto.request.AdministerDoseRequest;
import com.medicare.backend.features.vaccination.dto.request.CreateVaccinationRequest;
import com.medicare.backend.features.vaccination.dto.request.UpdateScheduledDoseRequest;
import com.medicare.backend.features.vaccination.entity.VaccinationDose;
import com.medicare.backend.features.vaccination.entity.VaccinationRecord;
import com.medicare.backend.features.vaccination.enums.DoseStatus;
import com.medicare.backend.features.vaccination.mapper.VaccinationMapper;
import com.medicare.backend.features.vaccination.repository.VaccinationDoseRepository;
import com.medicare.backend.features.vaccination.repository.VaccinationRecordRepository;
import com.medicare.backend.features.vaccination.dto.response.VaccinationRecordResponse;
import com.medicare.backend.core.api.PageResponse;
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
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class VaccinationServiceImplTest {

    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    @Mock
    private VaccinationDoseRepository vaccinationDoseRepository;

    @Mock
    private VaccinationRecordRepository vaccinationRecordRepository;

    @Mock
    private HealthProfileRepository healthProfileRepository;

    @Mock
    private FamilySecurityUtil familySecurityUtil;

    @Mock
    private VaccinationMapper vaccinationMapper;

    @Mock
    private CacheManager cacheManager; // Needed because we injected it in Service

    @InjectMocks
    private VaccinationServiceImpl vaccinationService;

    @Captor
    private ArgumentCaptor<List<VaccinationDose>> doseListCaptor;

    private VaccinationRecord record;
    private VaccinationDose dose1;
    private VaccinationDose dose2;
    private VaccinationDose dose3;

    @BeforeEach
    void setUp() {
        HealthProfile profile = HealthProfile.builder().build();
        profile.setId(1L);

        record = VaccinationRecord.builder()
                .healthProfile(profile)
                .vaccineName("Test Vaccine")
                .totalDoses(3)
                .doseIntervalDays(30)
                .build();
        record.setId(1L);

        // Ban đầu: Lịch dự kiến là 01/01, 31/01, 02/03 (cách 30 ngày)
        dose1 = VaccinationDose.builder()
                .vaccinationRecord(record)
                .doseNumber(1)
                .scheduledDate(LocalDate.of(2026, 1, 1))
                .status(DoseStatus.PENDING)
                .build();
        dose1.setId(1L);

        dose2 = VaccinationDose.builder()
                .vaccinationRecord(record)
                .doseNumber(2)
                .scheduledDate(LocalDate.of(2026, 1, 31))
                .status(DoseStatus.PENDING)
                .build();
        dose2.setId(2L);

        dose3 = VaccinationDose.builder()
                .vaccinationRecord(record)
                .doseNumber(3)
                .scheduledDate(LocalDate.of(2026, 3, 2))
                .status(DoseStatus.PENDING)
                .build();
        dose3.setId(3L);
    }

    @Test
    void administerDose_shouldRescheduleFutureDoses_whenAdministeredLate() {
        // Given
        AdministerDoseRequest request = new AdministerDoseRequest();
        // Tiêm trễ 5 ngày (06/01 thay vì 01/01)
        LocalDate actualDate = LocalDate.of(2026, 1, 6);
        request.setDateAdministered(actualDate);

        when(vaccinationDoseRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(dose1));
        doNothing().when(familySecurityUtil).checkCanWriteHealthProfile(any());
        when(vaccinationDoseRepository.findAllByVaccinationRecordIdOrderByDoseNumberAsc(1L))
                .thenReturn(Arrays.asList(dose1, dose2, dose3));

        dose1.setLocation("Old clinic");
        dose1.setNotes("Old notes");

        // When
        vaccinationService.administerDose(1L, request);

        // Then
        assertEquals(DoseStatus.COMPLETED, dose1.getStatus());
        assertEquals(actualDate, dose1.getDateAdministered());
        assertNull(dose1.getLocation());
        assertNull(dose1.getNotes());

        // Verify saveAll was called for future doses
        verify(vaccinationDoseRepository).saveAll(doseListCaptor.capture());
        List<VaccinationDose> updatedDoses = doseListCaptor.getValue();

        assertEquals(2, updatedDoses.size());

        // Mũi 2 phải được dịch sang: 06/01 + 30 ngày = 05/02
        assertEquals(LocalDate.of(2026, 2, 5), updatedDoses.get(0).getScheduledDate());

        // Mũi 3 phải được dịch sang: 06/01 + 60 ngày = 07/03
        assertEquals(LocalDate.of(2026, 3, 7), updatedDoses.get(1).getScheduledDate());
    }

    @Test
    void administerDose_doesNotRescheduleBoosterSentinelDose() {
        AdministerDoseRequest request = new AdministerDoseRequest();
        LocalDate actualDate = LocalDate.of(2026, 1, 6);
        request.setDateAdministered(actualDate);

        VaccinationDose booster = VaccinationDose.builder()
                .vaccinationRecord(record)
                .doseNumber(99)
                .scheduledDate(LocalDate.of(2027, 1, 1))
                .status(DoseStatus.PENDING)
                .build();

        when(vaccinationDoseRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(dose1));
        doNothing().when(familySecurityUtil).checkCanWriteHealthProfile(any());
        when(vaccinationDoseRepository.findAllByVaccinationRecordIdOrderByDoseNumberAsc(1L))
                .thenReturn(Arrays.asList(dose1, dose2, booster));

        vaccinationService.administerDose(1L, request);

        verify(vaccinationDoseRepository).saveAll(doseListCaptor.capture());
        List<VaccinationDose> updatedDoses = doseListCaptor.getValue();

        assertEquals(1, updatedDoses.size());
        assertEquals(2, updatedDoses.get(0).getDoseNumber());
        assertEquals(LocalDate.of(2026, 2, 5), updatedDoses.get(0).getScheduledDate());
        assertEquals(LocalDate.of(2027, 1, 1), booster.getScheduledDate());
    }

    @Test
    void administerDose_rejectsFutureAdministeredDate() {
        AdministerDoseRequest request = new AdministerDoseRequest();
        request.setDateAdministered(LocalDate.now(BUSINESS_ZONE).plusDays(1));

        when(vaccinationDoseRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(dose1));
        doNothing().when(familySecurityUtil).checkCanWriteHealthProfile(1L);

        assertThrows(com.medicare.backend.core.exception.BadRequestException.class,
                () -> vaccinationService.administerDose(1L, request));
        verify(vaccinationDoseRepository, never()).save(any(VaccinationDose.class));
    }

    @Test
    void administerDose_rejectsNullRequestBeforeDoseLookup() {
        assertThrows(com.medicare.backend.core.exception.BadRequestException.class,
                () -> vaccinationService.administerDose(1L, null));

        verifyNoInteractions(vaccinationDoseRepository, familySecurityUtil);
    }

    @Test
    void updateScheduledDose_updatesPendingDoseByStableIdAndPreservesStatus() {
        LocalDate newScheduledDate = LocalDate.now(BUSINESS_ZONE).plusDays(7);
        UpdateScheduledDoseRequest request = UpdateScheduledDoseRequest.builder()
                .scheduledDate(newScheduledDate)
                .location("New clinic")
                .notes("Bring vaccination book")
                .build();

        when(vaccinationDoseRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(dose2));
        doNothing().when(familySecurityUtil).checkCanWriteHealthProfile(1L);
        when(vaccinationDoseRepository.save(dose2)).thenReturn(dose2);
        when(vaccinationDoseRepository.findAllByVaccinationRecordIdOrderByDoseNumberAsc(1L))
                .thenReturn(Arrays.asList(dose1, dose2, dose3));

        vaccinationService.updateScheduledDose(2L, request);

        assertEquals(DoseStatus.PENDING, dose2.getStatus());
        assertEquals(newScheduledDate, dose2.getScheduledDate());
        assertEquals("New clinic", dose2.getLocation());
        assertEquals("Bring vaccination book", dose2.getNotes());
        verify(vaccinationDoseRepository).save(dose2);
        verify(vaccinationDoseRepository).findByIdForUpdate(2L);
    }

    @Test
    void updateScheduledDose_rejectsCompletedDoseWithoutMutation() {
        UpdateScheduledDoseRequest request = UpdateScheduledDoseRequest.builder()
                .scheduledDate(LocalDate.now(BUSINESS_ZONE).plusDays(1))
                .build();
        dose2.setStatus(DoseStatus.COMPLETED);
        dose2.setDateAdministered(LocalDate.now(BUSINESS_ZONE));

        when(vaccinationDoseRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(dose2));
        doNothing().when(familySecurityUtil).checkCanWriteHealthProfile(1L);

        assertThrows(com.medicare.backend.core.exception.BadRequestException.class,
                () -> vaccinationService.updateScheduledDose(2L, request));
        verify(vaccinationDoseRepository, never()).save(any(VaccinationDose.class));
        assertEquals(DoseStatus.COMPLETED, dose2.getStatus());
    }

    @Test
    void updateScheduledDose_rejectsNullRequestBeforeDoseLookup() {
        assertThrows(com.medicare.backend.core.exception.BadRequestException.class,
                () -> vaccinationService.updateScheduledDose(2L, null));

        verifyNoInteractions(vaccinationDoseRepository, familySecurityUtil);
    }

    @Test
    void vaccinationMutationContracts_failClosedBeforeRepositoryOrAuthorizationAccess() {
        CreateVaccinationRequest invalidProfile = CreateVaccinationRequest.builder()
                .vaccineName("Test Vaccine")
                .doseNumber(1)
                .status("PENDING")
                .date(LocalDate.now(BUSINESS_ZONE).plusDays(1))
                .build();
        CreateVaccinationRequest invalidDose = CreateVaccinationRequest.builder()
                .vaccineName("Test Vaccine")
                .doseNumber(0)
                .status("PENDING")
                .date(LocalDate.now(BUSINESS_ZONE).plusDays(1))
                .build();
        UpdateScheduledDoseRequest missingDate = UpdateScheduledDoseRequest.builder().build();
        AdministerDoseRequest missingAdministeredDate = AdministerDoseRequest.builder().build();
        AdministerDoseRequest oversizedNotes = AdministerDoseRequest.builder()
                .dateAdministered(LocalDate.now(BUSINESS_ZONE))
                .notes("x".repeat(2001))
                .build();

        assertThrows(BadRequestException.class, () -> vaccinationService.createVaccinationPlan(0L, invalidProfile));
        assertThrows(BadRequestException.class, () -> vaccinationService.createVaccinationPlan(1L, invalidDose));
        assertThrows(BadRequestException.class, () -> vaccinationService.updateScheduledDose(0L, missingDate));
        assertThrows(BadRequestException.class, () -> vaccinationService.administerDose(0L, missingAdministeredDate));
        assertThrows(BadRequestException.class, () -> vaccinationService.administerDose(1L, missingAdministeredDate));
        assertThrows(BadRequestException.class, () -> vaccinationService.administerDose(1L, oversizedNotes));

        verifyNoInteractions(
                vaccinationDoseRepository,
                vaccinationRecordRepository,
                healthProfileRepository,
                familySecurityUtil,
                cacheManager
        );
    }

    @Test
    void createVaccinationPlan_rejectsFutureCompletedDateBeforePersistence() {
        com.medicare.backend.features.vaccination.dto.request.CreateVaccinationRequest request =
                com.medicare.backend.features.vaccination.dto.request.CreateVaccinationRequest.builder()
                        .vaccineName("Test Vaccine")
                        .doseNumber(1)
                        .status("COMPLETED")
                        .date(LocalDate.now(BUSINESS_ZONE).plusDays(1))
                        .build();

        when(healthProfileRepository.findByIdForUpdateAndDeletedAtIsNull(1L)).thenReturn(Optional.of(record.getHealthProfile()));
        doNothing().when(familySecurityUtil).checkCanWriteHealthProfile(1L);

        assertThrows(com.medicare.backend.core.exception.BadRequestException.class,
                () -> vaccinationService.createVaccinationPlan(1L, request));
        verify(vaccinationRecordRepository, never()).save(any(VaccinationRecord.class));
        verify(vaccinationDoseRepository, never()).save(any(VaccinationDose.class));
    }

    @Test
    void createVaccinationPlan_rejectsPastPendingDateBeforePersistence() {
        CreateVaccinationRequest request = CreateVaccinationRequest.builder()
                .vaccineName("Test Vaccine")
                .doseNumber(1)
                .status("PENDING")
                .date(LocalDate.now(BUSINESS_ZONE).minusDays(1))
                .build();

        when(healthProfileRepository.findByIdForUpdateAndDeletedAtIsNull(1L)).thenReturn(Optional.of(record.getHealthProfile()));
        doNothing().when(familySecurityUtil).checkCanWriteHealthProfile(1L);

        assertThrows(com.medicare.backend.core.exception.BadRequestException.class,
                () -> vaccinationService.createVaccinationPlan(1L, request));
        verify(vaccinationRecordRepository, never()).save(any(VaccinationRecord.class));
        verify(vaccinationDoseRepository, never()).save(any(VaccinationDose.class));
    }

    @Test
    void createVaccinationPlan_rejectsUnknownStatusAtServiceBoundary() {
        CreateVaccinationRequest request = CreateVaccinationRequest.builder()
                .vaccineName("Test Vaccine")
                .doseNumber(1)
                .status("UNKNOWN")
                .date(LocalDate.now(BUSINESS_ZONE).plusDays(1))
                .build();

        assertThrows(com.medicare.backend.core.exception.BadRequestException.class,
                () -> vaccinationService.createVaccinationPlan(1L, request));
        verifyNoInteractions(familySecurityUtil, healthProfileRepository,
                vaccinationRecordRepository, vaccinationDoseRepository);
    }

    @Test
    void createVaccinationPlan_rejectsMissingStatusAtServiceBoundary() {
        CreateVaccinationRequest request = CreateVaccinationRequest.builder()
                .vaccineName("Test Vaccine")
                .doseNumber(1)
                .date(LocalDate.now(BUSINESS_ZONE).plusDays(1))
                .build();

        assertThrows(com.medicare.backend.core.exception.BadRequestException.class,
                () -> vaccinationService.createVaccinationPlan(1L, request));
        verifyNoInteractions(familySecurityUtil, healthProfileRepository,
                vaccinationRecordRepository, vaccinationDoseRepository);
    }

    @Test
    void createVaccinationPlan_rejectsMissingDoseNumberBeforePersistence() {
        CreateVaccinationRequest request = CreateVaccinationRequest.builder()
                .vaccineName("Test Vaccine")
                .status("PENDING")
                .date(LocalDate.now(BUSINESS_ZONE).plusDays(1))
                .build();

        assertThrows(com.medicare.backend.core.exception.BadRequestException.class,
                () -> vaccinationService.createVaccinationPlan(1L, request));
        verifyNoInteractions(familySecurityUtil, healthProfileRepository,
                vaccinationRecordRepository, vaccinationDoseRepository);
    }

    @Test
    void createVaccinationPlan_createsNewRecordWithDoseIntervalDays() {
        CreateVaccinationRequest request = CreateVaccinationRequest.builder()
                .vaccineName("New Vaccine")
                .doseNumber(1)
                .status("PENDING")
                .date(LocalDate.now(BUSINESS_ZONE).plusDays(7))
                .doseIntervalDays(45)
                .build();

        HealthProfile profile = record.getHealthProfile();
        when(healthProfileRepository.findByIdForUpdateAndDeletedAtIsNull(1L)).thenReturn(Optional.of(profile));
        doNothing().when(familySecurityUtil).checkCanWriteHealthProfile(1L);
        when(vaccinationRecordRepository.findByHealthProfileIdAndVaccineNameIgnoreCase(1L, "New Vaccine"))
                .thenReturn(Optional.empty());
        when(vaccinationRecordRepository.save(any(VaccinationRecord.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(vaccinationDoseRepository.findByVaccinationRecordIdAndDoseNumber(any(), eq(1)))
                .thenReturn(Optional.empty());
        when(vaccinationDoseRepository.save(any(VaccinationDose.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(vaccinationDoseRepository.findAllByVaccinationRecordIdOrderByDoseNumberAsc(any()))
                .thenReturn(List.of(dose1));

        vaccinationService.createVaccinationPlan(1L, request);
        verify(healthProfileRepository).findByIdForUpdateAndDeletedAtIsNull(1L);

        ArgumentCaptor<VaccinationRecord> recordCaptor = ArgumentCaptor.forClass(VaccinationRecord.class);
        verify(vaccinationRecordRepository).save(recordCaptor.capture());
        assertEquals(45, recordCaptor.getValue().getDoseIntervalDays());
    }

    @Test
    void createVaccinationPlan_existingRecord_preservesIntervalWhenNullInRequest() {
        CreateVaccinationRequest request = CreateVaccinationRequest.builder()
                .vaccineName("Test Vaccine")
                .doseNumber(1)
                .status("PENDING")
                .date(LocalDate.now(BUSINESS_ZONE).plusDays(7))
                .doseIntervalDays(null)
                .build();

        HealthProfile profile = record.getHealthProfile();
        when(healthProfileRepository.findByIdForUpdateAndDeletedAtIsNull(1L)).thenReturn(Optional.of(profile));
        doNothing().when(familySecurityUtil).checkCanWriteHealthProfile(1L);
        when(vaccinationRecordRepository.findByHealthProfileIdAndVaccineNameIgnoreCase(1L, "Test Vaccine"))
                .thenReturn(Optional.of(record));
        when(vaccinationDoseRepository.findByVaccinationRecordIdAndDoseNumber(record.getId(), 1))
                .thenReturn(Optional.of(dose1));
        when(vaccinationDoseRepository.save(any(VaccinationDose.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        dose1.setLocation("Old clinic");
        dose1.setNotes("Old notes");

        vaccinationService.createVaccinationPlan(1L, request);

        assertEquals(30, record.getDoseIntervalDays());
        assertNull(dose1.getLocation());
        assertNull(dose1.getNotes());
        verify(vaccinationRecordRepository, never()).save(any(VaccinationRecord.class));
    }

    @Test
    void createVaccinationPlan_existingRecord_updatesIntervalWhenProvidedInRequest() {
        CreateVaccinationRequest request = CreateVaccinationRequest.builder()
                .vaccineName("Test Vaccine")
                .doseNumber(1)
                .status("PENDING")
                .date(LocalDate.now(BUSINESS_ZONE).plusDays(7))
                .doseIntervalDays(60)
                .build();

        HealthProfile profile = record.getHealthProfile();
        when(healthProfileRepository.findByIdForUpdateAndDeletedAtIsNull(1L)).thenReturn(Optional.of(profile));
        doNothing().when(familySecurityUtil).checkCanWriteHealthProfile(1L);
        when(vaccinationRecordRepository.findByHealthProfileIdAndVaccineNameIgnoreCase(1L, "Test Vaccine"))
                .thenReturn(Optional.of(record));
        when(vaccinationRecordRepository.save(record)).thenReturn(record);
        when(vaccinationDoseRepository.findByVaccinationRecordIdAndDoseNumber(record.getId(), 1))
                .thenReturn(Optional.of(dose1));
        when(vaccinationDoseRepository.save(any(VaccinationDose.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        vaccinationService.createVaccinationPlan(1L, request);

        assertEquals(60, record.getDoseIntervalDays());
        verify(vaccinationRecordRepository).save(record);
    }

    @Test
    void createVaccinationPlan_rejectsOverwritingCompletedDose() {
        CreateVaccinationRequest request = CreateVaccinationRequest.builder()
                .vaccineName("Test Vaccine")
                .doseNumber(1)
                .status("PENDING")
                .date(LocalDate.now(BUSINESS_ZONE).plusDays(7))
                .build();
        dose1.setStatus(DoseStatus.COMPLETED);
        dose1.setDateAdministered(LocalDate.of(2026, 1, 1));

        when(healthProfileRepository.findByIdForUpdateAndDeletedAtIsNull(1L)).thenReturn(Optional.of(record.getHealthProfile()));
        doNothing().when(familySecurityUtil).checkCanWriteHealthProfile(1L);
        when(vaccinationRecordRepository.findByHealthProfileIdAndVaccineNameIgnoreCase(1L, "Test Vaccine"))
                .thenReturn(Optional.of(record));
        when(vaccinationDoseRepository.findByVaccinationRecordIdAndDoseNumber(record.getId(), 1))
                .thenReturn(Optional.of(dose1));

        assertThrows(com.medicare.backend.core.exception.BadRequestException.class,
                () -> vaccinationService.createVaccinationPlan(1L, request));
        verify(vaccinationDoseRepository, never()).save(any(VaccinationDose.class));
        assertEquals(LocalDate.of(2026, 1, 1), dose1.getDateAdministered());
    }

    @Test
    void getVaccinationHistory_loadsDosesWithOneBatchQuery() {
        VaccinationRecord secondRecord = VaccinationRecord.builder()
                .healthProfile(record.getHealthProfile())
                .vaccineName("Second Vaccine")
                .totalDoses(1)
                .build();
        secondRecord.setId(2L);
        VaccinationDose secondDose = VaccinationDose.builder()
                .vaccinationRecord(secondRecord)
                .doseNumber(1)
                .status(DoseStatus.PENDING)
                .build();

        when(vaccinationRecordRepository.findAllByHealthProfileId(1L))
                .thenReturn(List.of(record, secondRecord));
        when(vaccinationDoseRepository.findAllByVaccinationRecordIdInOrderByRecordIdAndDoseNumber(anyList()))
                .thenReturn(List.of(dose1, secondDose));
        when(familySecurityUtil.checkCanReadHealthProfile(1L)).thenReturn(record.getHealthProfile());

        vaccinationService.getVaccinationHistory(1L);

        verify(vaccinationDoseRepository).findAllByVaccinationRecordIdInOrderByRecordIdAndDoseNumber(List.of(1L, 2L));
        verify(vaccinationDoseRepository, never()).findAllByVaccinationRecordIdOrderByDoseNumberAsc(anyLong());
        verify(vaccinationMapper).toRecordResponseWithDoses(record, List.of(dose1));
        verify(vaccinationMapper).toRecordResponseWithDoses(secondRecord, List.of(secondDose));
    }

    @Test
    void getVaccinationHistoryPage_preservesPageMetadataAndBatchesDoses() {
        when(vaccinationRecordRepository.findPageByHealthProfileIdOrderByCreatedAtAscIdAsc(
                eq(1L), eq(PageRequest.of(1, 1))))
                .thenReturn(new PageImpl<>(List.of(record), PageRequest.of(1, 1), 2));
        when(vaccinationDoseRepository.findAllByVaccinationRecordIdInOrderByRecordIdAndDoseNumber(List.of(1L)))
                .thenReturn(List.of(dose1));
        when(familySecurityUtil.checkCanReadHealthProfile(1L)).thenReturn(record.getHealthProfile());

        PageResponse<VaccinationRecordResponse> response = vaccinationService
                .getVaccinationHistoryPage(1L, PageRequest.of(1, 1));

        assertEquals(1, response.getPage());
        assertEquals(1, response.getSize());
        assertEquals(2L, response.getTotalElements());
        assertEquals(2, response.getTotalPages());
        assertTrue(response.isLast());
        assertEquals(1, response.getContent().size());
        verify(vaccinationDoseRepository)
                .findAllByVaccinationRecordIdInOrderByRecordIdAndDoseNumber(List.of(1L));
    }

    @Test
    void createVaccinationPlan_boosterDose_doesNotIncreaseTotalDoses() {
        CreateVaccinationRequest request = CreateVaccinationRequest.builder()
                .vaccineName("Test Vaccine")
                .doseNumber(99)
                .status("PENDING")
                .date(LocalDate.now(BUSINESS_ZONE).plusDays(7))
                .build();

        HealthProfile profile = record.getHealthProfile();
        when(healthProfileRepository.findByIdForUpdateAndDeletedAtIsNull(1L)).thenReturn(Optional.of(profile));
        doNothing().when(familySecurityUtil).checkCanWriteHealthProfile(1L);
        when(vaccinationRecordRepository.findByHealthProfileIdAndVaccineNameIgnoreCase(1L, "Test Vaccine"))
                .thenReturn(Optional.of(record));
        when(vaccinationDoseRepository.findByVaccinationRecordIdAndDoseNumber(record.getId(), 99))
                .thenReturn(Optional.empty());
        when(vaccinationDoseRepository.save(any(VaccinationDose.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(vaccinationDoseRepository.findAllByVaccinationRecordIdOrderByDoseNumberAsc(record.getId()))
                .thenReturn(List.of(dose1, dose2, dose3));

        vaccinationService.createVaccinationPlan(1L, request);

        assertEquals(3, record.getTotalDoses());
        verify(vaccinationRecordRepository, never()).save(record);
    }

    @Test
    void createVaccinationPlan_completedStatus_reschedulesFuturePendingDoses() {
        CreateVaccinationRequest request = CreateVaccinationRequest.builder()
                .vaccineName("Test Vaccine")
                .doseNumber(1)
                .status("COMPLETED")
                .date(LocalDate.of(2026, 1, 6))
                .build();

        HealthProfile profile = record.getHealthProfile();
        when(healthProfileRepository.findByIdForUpdateAndDeletedAtIsNull(1L)).thenReturn(Optional.of(profile));
        doNothing().when(familySecurityUtil).checkCanWriteHealthProfile(1L);
        when(vaccinationRecordRepository.findByHealthProfileIdAndVaccineNameIgnoreCase(1L, "Test Vaccine"))
                .thenReturn(Optional.of(record));
        when(vaccinationDoseRepository.findByVaccinationRecordIdAndDoseNumber(record.getId(), 1))
                .thenReturn(Optional.of(dose1));
        when(vaccinationDoseRepository.save(any(VaccinationDose.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(vaccinationDoseRepository.findAllByVaccinationRecordIdOrderByDoseNumberAsc(record.getId()))
                .thenReturn(List.of(dose1, dose2, dose3));

        vaccinationService.createVaccinationPlan(1L, request);

        assertEquals(DoseStatus.COMPLETED, dose1.getStatus());
        assertEquals(LocalDate.of(2026, 1, 6), dose1.getDateAdministered());

        verify(vaccinationDoseRepository).saveAll(doseListCaptor.capture());
        List<VaccinationDose> updatedDoses = doseListCaptor.getValue();

        assertEquals(2, updatedDoses.size());
        assertEquals(LocalDate.of(2026, 2, 5), updatedDoses.get(0).getScheduledDate());
        assertEquals(LocalDate.of(2026, 3, 7), updatedDoses.get(1).getScheduledDate());
    }
}
