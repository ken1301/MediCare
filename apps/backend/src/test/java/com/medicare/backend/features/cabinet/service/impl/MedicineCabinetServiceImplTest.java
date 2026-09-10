package com.medicare.backend.features.cabinet.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.features.cabinet.dto.request.CabinetCreateRequest;
import com.medicare.backend.features.cabinet.dto.request.CabinetMedicineUpdateRequest;
import com.medicare.backend.features.cabinet.dto.request.CabinetMedicineRequest;
import com.medicare.backend.features.cabinet.entity.CabinetMedicine;
import com.medicare.backend.features.cabinet.entity.CabinetMedicineIdempotencyRecord;
import com.medicare.backend.features.cabinet.entity.MedicineCabinet;
import com.medicare.backend.features.cabinet.dto.response.CabinetMedicineResponse;
import com.medicare.backend.features.cabinet.mapper.CabinetMapper;
import com.medicare.backend.features.cabinet.repository.CabinetMedicineRepository;
import com.medicare.backend.features.cabinet.repository.CabinetMedicineIdempotencyRecordRepository;
import com.medicare.backend.features.cabinet.repository.MedicineCabinetRepository;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.family.entity.Family;
import com.medicare.backend.features.family.repository.FamilyRepository;
import com.medicare.backend.features.family.util.FamilySecurityUtil;
import com.medicare.backend.features.medication.enums.MedicineUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collections;
import java.util.Optional;
import java.util.TimeZone;

import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MedicineCabinetServiceImplTest {

    @Mock
    private MedicineCabinetRepository cabinetRepository;
    @Mock
    private CabinetMedicineRepository medicineRepository;
    @Mock
    private FamilyRepository familyRepository;
    @Mock
    private CabinetMapper cabinetMapper;
    @Mock
    private FamilySecurityUtil familySecurityUtil;
    @Mock
    private CabinetMedicineIdempotencyRecordRepository idempotencyRecordRepository;
    @Spy
    private ObjectMapper objectMapper = new ObjectMapper();

    @InjectMocks
    private MedicineCabinetServiceImpl service;

    @Test
    void createCabinet_rejectsNullPayloadBeforeAuthorizationOrPersistence() {
        assertThrows(BadRequestException.class, () -> service.createCabinet(null));

        verifyNoInteractions(familySecurityUtil, familyRepository, cabinetRepository);
    }

    @Test
    void createCabinetLocksFamilyBeforeDuplicateCheck() {
        Family family = new Family();
        family.setId(20L);
        when(familyRepository.findByIdForUpdate(20L)).thenReturn(Optional.of(family));
        when(cabinetRepository.findByFamilyId(20L)).thenReturn(Optional.empty());
        when(cabinetRepository.save(any(MedicineCabinet.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        service.createCabinet(CabinetCreateRequest.builder()
                .familyId(20L)
                .name("Tủ thuốc gia đình")
                .build());

        verify(familyRepository).findByIdForUpdate(20L);
        verify(familyRepository, never()).findById(20L);
        verify(cabinetRepository).findByFamilyId(20L);
        verify(cabinetRepository).save(any(MedicineCabinet.class));
    }

    @Test
    void getMedicinesPage_preservesFamilyAuthorizationAndExpiredFilterMetadata() {
        Family family = new Family();
        family.setId(20L);
        MedicineCabinet cabinet = MedicineCabinet.builder().family(family).build();
        cabinet.setId(10L);
        CabinetMedicine medicine = CabinetMedicine.builder()
                .cabinet(cabinet)
                .medicineName("Paracetamol")
                .build();
        PageRequest pageRequest = PageRequest.of(1, 2);

        when(cabinetRepository.findById(10L)).thenReturn(Optional.of(cabinet));
        when(medicineRepository.findExpiredPageByCabinetId(
                anyLong(), any(LocalDate.class), org.mockito.ArgumentMatchers.eq(pageRequest)))
                .thenReturn(new PageImpl<>(java.util.List.of(medicine), pageRequest, 5));
        when(cabinetMapper.toMedicineResponse(medicine)).thenReturn(null);

        com.medicare.backend.core.api.PageResponse<CabinetMedicineResponse> response =
                service.getMedicinesPage(10L, "expired", pageRequest);

        assertEquals(1, response.getPage());
        assertEquals(2, response.getSize());
        assertEquals(5, response.getTotalElements());
        assertEquals(3, response.getTotalPages());
        verify(familySecurityUtil).checkUserBelongsToFamily(20L);
        verify(medicineRepository).findExpiredPageByCabinetId(
                anyLong(), any(LocalDate.class), org.mockito.ArgumentMatchers.eq(pageRequest));
    }

    @Test
    void addMedicineLocksCabinetBeforeMergingSameMedicine() {
        Family family = new Family();
        family.setId(20L);
        MedicineCabinet cabinet = MedicineCabinet.builder().family(family).build();
        cabinet.setId(10L);
        CabinetMedicine existing = CabinetMedicine.builder()
                .cabinet(cabinet)
                .medicineName("Paracetamol")
                .quantity(new BigDecimal("2"))
                .build();

        when(cabinetRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(cabinet));
        when(medicineRepository.findByCabinetIdAndMedicineNameIgnoreCase(10L, "paracetamol"))
                .thenReturn(Optional.of(existing));
        when(medicineRepository.save(existing)).thenReturn(existing);

        service.addMedicine(10L, CabinetMedicineRequest.builder()
                .medicineName("paracetamol")
                .quantity(new BigDecimal("5"))
                .build());

        verify(cabinetRepository).findByIdForUpdate(10L);
        verify(cabinetRepository, never()).findById(10L);
        assertEquals(new BigDecimal("7"), existing.getQuantity());
        verify(medicineRepository).save(existing);
    }

    @Test
    void addMedicineWithSameIdempotencyKeyReplaysWithoutAddingQuantityTwice() throws Exception {
        Family family = new Family();
        family.setId(20L);
        MedicineCabinet cabinet = MedicineCabinet.builder().family(family).build();
        cabinet.setId(10L);
        CabinetMedicine saved = CabinetMedicine.builder()
                .cabinet(cabinet)
                .medicineName("Paracetamol")
                .quantity(new BigDecimal("5"))
                .build();
        User user = User.builder().email("member@example.com").build();
        user.setId(99L);
        CabinetMedicineResponse response = CabinetMedicineResponse.builder()
                .id(30L)
                .medicineName("Paracetamol")
                .quantity(new BigDecimal("5"))
                .build();
        CabinetMedicineIdempotencyRecord record = CabinetMedicineIdempotencyRecord.builder()
                .user(user)
                .cabinetId(10L)
                .status("IN_PROGRESS")
                .expiresAt(Instant.now().plusSeconds(3600))
                .build();

        when(cabinetRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(cabinet));
        when(familySecurityUtil.getCurrentUser()).thenReturn(user);
        when(idempotencyRecordRepository.findByUserIdAndKeyHash(anyLong(), anyString()))
                .thenReturn(Optional.empty(), Optional.of(record), Optional.of(record));
        when(idempotencyRecordRepository.tryClaim(
                anyLong(), anyLong(), anyString(), anyString(), any(Instant.class)))
                .thenAnswer(invocation -> {
                    record.setRequestHash(invocation.getArgument(3, String.class));
                    return 1;
                });
        when(medicineRepository.findByCabinetIdAndMedicineNameIgnoreCase(10L, "Paracetamol"))
                .thenReturn(Optional.empty());
        when(medicineRepository.save(any(CabinetMedicine.class))).thenReturn(saved);
        when(cabinetMapper.toMedicineResponse(saved)).thenReturn(response);

        CabinetMedicineRequest request = CabinetMedicineRequest.builder()
                .medicineName("Paracetamol")
                .quantity(new BigDecimal("5"))
                .build();

        CabinetMedicineResponse first = service.addMedicine(10L, request, "ocr-batch-item-1");
        CabinetMedicineResponse replay = service.addMedicine(10L, request, "ocr-batch-item-1");

        assertEquals(response, first);
        assertEquals(response, replay);
        assertEquals("COMPLETED", record.getStatus());
        verify(medicineRepository, times(1))
                .findByCabinetIdAndMedicineNameIgnoreCase(10L, "Paracetamol");
        verify(medicineRepository, times(1)).save(any(CabinetMedicine.class));
        verify(idempotencyRecordRepository, times(1)).save(record);
    }

    @Test
    void addMedicineRejectsIdempotencyKeyReuseWithDifferentPayload() {
        Family family = new Family();
        family.setId(20L);
        MedicineCabinet cabinet = MedicineCabinet.builder().family(family).build();
        cabinet.setId(10L);
        User user = User.builder().email("member@example.com").build();
        user.setId(99L);
        CabinetMedicineIdempotencyRecord record = CabinetMedicineIdempotencyRecord.builder()
                .user(user)
                .cabinetId(10L)
                .requestHash("different-payload")
                .status("COMPLETED")
                .expiresAt(Instant.now().plusSeconds(3600))
                .build();

        when(cabinetRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(cabinet));
        when(familySecurityUtil.getCurrentUser()).thenReturn(user);
        when(idempotencyRecordRepository.findByUserIdAndKeyHash(anyLong(), anyString()))
                .thenReturn(Optional.of(record));

        assertThrows(BadRequestException.class, () -> service.addMedicine(
                10L,
                CabinetMedicineRequest.builder()
                        .medicineName("Paracetamol")
                        .quantity(new BigDecimal("5"))
                        .build(),
                "ocr-batch-item-1"
        ));

        verifyNoInteractions(medicineRepository, cabinetMapper);
        verify(idempotencyRecordRepository, never()).tryClaim(
                anyLong(), anyLong(), anyString(), anyString(), any(Instant.class));
    }

    @Test
    void addMedicineRejectsConflictingInventoryUnitsWhenMerging() {
        Family family = new Family();
        family.setId(20L);
        MedicineCabinet cabinet = MedicineCabinet.builder().family(family).build();
        cabinet.setId(10L);
        CabinetMedicine existing = CabinetMedicine.builder()
                .cabinet(cabinet)
                .medicineName("Paracetamol")
                .quantity(new BigDecimal("2"))
                .inventoryUnit(MedicineUnit.TABLET)
                .build();

        when(cabinetRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(cabinet));
        when(medicineRepository.findByCabinetIdAndMedicineNameIgnoreCase(10L, "paracetamol"))
                .thenReturn(Optional.of(existing));

        assertThrows(BadRequestException.class, () -> service.addMedicine(10L, CabinetMedicineRequest.builder()
                .medicineName("paracetamol")
                .quantity(new BigDecimal("5"))
                .inventoryUnit(MedicineUnit.ML)
                .build()));

        verify(medicineRepository, never()).save(any());
    }

    @Test
    void addMedicineAllowsMergingNullUnitToTypedUnit() {
        Family family = new Family();
        family.setId(20L);
        MedicineCabinet cabinet = MedicineCabinet.builder().family(family).build();
        cabinet.setId(10L);
        CabinetMedicine existing = CabinetMedicine.builder()
                .cabinet(cabinet)
                .medicineName("Paracetamol")
                .quantity(new BigDecimal("2"))
                .inventoryUnit(null)
                .build();

        when(cabinetRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(cabinet));
        when(medicineRepository.findByCabinetIdAndMedicineNameIgnoreCase(10L, "paracetamol"))
                .thenReturn(Optional.of(existing));
        when(medicineRepository.save(existing)).thenReturn(existing);

        service.addMedicine(10L, CabinetMedicineRequest.builder()
                .medicineName("paracetamol")
                .quantity(new BigDecimal("3"))
                .inventoryUnit(MedicineUnit.TABLET)
                .build());

        assertEquals(MedicineUnit.TABLET, existing.getInventoryUnit());
        assertEquals(new BigDecimal("5"), existing.getQuantity());
        verify(medicineRepository).save(existing);
    }

    @Test
    void addMedicineRejectsQuantityBelowMinimum() {
        Family family = new Family();
        family.setId(20L);
        MedicineCabinet cabinet = MedicineCabinet.builder().family(family).build();
        cabinet.setId(10L);

        when(cabinetRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(cabinet));

        assertThrows(BadRequestException.class, () -> service.addMedicine(10L, CabinetMedicineRequest.builder()
                .medicineName("Paracetamol")
                .quantity(new BigDecimal("0.0001"))
                .build()));

        verify(medicineRepository, never()).save(any());
    }

    @Test
    void addMedicineRejectsQuantityExceedingThreeDecimals() {
        Family family = new Family();
        family.setId(20L);
        MedicineCabinet cabinet = MedicineCabinet.builder().family(family).build();
        cabinet.setId(10L);

        when(cabinetRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(cabinet));

        assertThrows(BadRequestException.class, () -> service.addMedicine(10L, CabinetMedicineRequest.builder()
                .medicineName("Paracetamol")
                .quantity(new BigDecimal("1.2345"))
                .build()));

        verify(medicineRepository, never()).save(any());
    }

    @Test
    void updateMedicineLocksCabinetBeforeChecking() {
        Family family = new Family();
        family.setId(20L);
        MedicineCabinet cabinet = MedicineCabinet.builder().family(family).build();
        cabinet.setId(10L);
        CabinetMedicine medicine = CabinetMedicine.builder()
                .cabinet(cabinet).medicineName("Paracetamol").quantity(new BigDecimal("2")).build();
        medicine.setId(30L);

        when(cabinetRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(cabinet));
        when(medicineRepository.findByIdForUpdate(30L)).thenReturn(Optional.of(medicine));
        when(medicineRepository.save(medicine)).thenReturn(medicine);

        service.updateMedicine(10L, 30L, CabinetMedicineUpdateRequest.builder().quantity(new BigDecimal("5")).build());

        verify(cabinetRepository).findByIdForUpdate(10L);
        verify(cabinetRepository, never()).findById(10L);
        verify(medicineRepository).save(medicine);
    }

    @Test
    void updateMedicine_rejectsNullPayloadBeforeLookupOrMutation() {
        assertThrows(BadRequestException.class,
                () -> service.updateMedicine(10L, 30L, null));

        verifyNoInteractions(cabinetRepository, medicineRepository, familySecurityUtil);
    }

    @Test
    void updateMedicineRejectsChangingTypedUnitWhileQuantityPositive() {
        Family family = new Family();
        family.setId(20L);
        MedicineCabinet cabinet = MedicineCabinet.builder().family(family).build();
        cabinet.setId(10L);
        CabinetMedicine medicine = CabinetMedicine.builder()
                .cabinet(cabinet)
                .medicineName("Ventolin")
                .quantity(new BigDecimal("2.5"))
                .inventoryUnit(MedicineUnit.PUFF)
                .build();
        medicine.setId(30L);

        when(cabinetRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(cabinet));
        when(medicineRepository.findByIdForUpdate(30L)).thenReturn(Optional.of(medicine));

        assertThrows(BadRequestException.class, () -> service.updateMedicine(10L, 30L,
                CabinetMedicineUpdateRequest.builder().inventoryUnit(MedicineUnit.TABLET).build()));

        verify(medicineRepository, never()).save(any());
    }

    @Test
    void updateMedicineAllowsChangingTypedUnitWhenQuantityZero() {
        Family family = new Family();
        family.setId(20L);
        MedicineCabinet cabinet = MedicineCabinet.builder().family(family).build();
        cabinet.setId(10L);
        CabinetMedicine medicine = CabinetMedicine.builder()
                .cabinet(cabinet)
                .medicineName("Ventolin")
                .quantity(BigDecimal.ZERO)
                .inventoryUnit(MedicineUnit.PUFF)
                .build();
        medicine.setId(30L);

        when(cabinetRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(cabinet));
        when(medicineRepository.findByIdForUpdate(30L)).thenReturn(Optional.of(medicine));
        when(medicineRepository.save(medicine)).thenReturn(medicine);

        service.updateMedicine(10L, 30L,
                CabinetMedicineUpdateRequest.builder().inventoryUnit(MedicineUnit.TABLET).build());

        assertEquals(MedicineUnit.TABLET, medicine.getInventoryUnit());
        verify(medicineRepository).save(medicine);
    }

    @Test
    void updateMedicineAllowsSettingUnitFromNullToTyped() {
        Family family = new Family();
        family.setId(20L);
        MedicineCabinet cabinet = MedicineCabinet.builder().family(family).build();
        cabinet.setId(10L);
        CabinetMedicine medicine = CabinetMedicine.builder()
                .cabinet(cabinet)
                .medicineName("Paracetamol")
                .quantity(new BigDecimal("10"))
                .inventoryUnit(null)
                .build();
        medicine.setId(30L);

        when(cabinetRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(cabinet));
        when(medicineRepository.findByIdForUpdate(30L)).thenReturn(Optional.of(medicine));
        when(medicineRepository.save(medicine)).thenReturn(medicine);

        service.updateMedicine(10L, 30L,
                CabinetMedicineUpdateRequest.builder().inventoryUnit(MedicineUnit.TABLET).build());

        assertEquals(MedicineUnit.TABLET, medicine.getInventoryUnit());
        verify(medicineRepository).save(medicine);
    }

    @Test
    void updateMedicineRejectsNegativeQuantity() {
        Family family = new Family();
        family.setId(20L);
        MedicineCabinet cabinet = MedicineCabinet.builder().family(family).build();
        cabinet.setId(10L);
        CabinetMedicine medicine = CabinetMedicine.builder()
                .cabinet(cabinet)
                .medicineName("Paracetamol")
                .quantity(new BigDecimal("10"))
                .build();
        medicine.setId(30L);

        when(cabinetRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(cabinet));
        when(medicineRepository.findByIdForUpdate(30L)).thenReturn(Optional.of(medicine));

        assertThrows(BadRequestException.class, () -> service.updateMedicine(10L, 30L,
                CabinetMedicineUpdateRequest.builder().quantity(new BigDecimal("-1")).build()));

        verify(medicineRepository, never()).save(any());
    }

    @Test
    void updateMedicineRejectsRenameToExistingMedicine() {
        Family family = new Family();
        family.setId(20L);
        MedicineCabinet cabinet = MedicineCabinet.builder().family(family).build();
        cabinet.setId(10L);
        CabinetMedicine medicine = CabinetMedicine.builder()
                .cabinet(cabinet).medicineName("Paracetamol").quantity(new BigDecimal("2")).build();
        medicine.setId(30L);
        CabinetMedicine conflict = CabinetMedicine.builder()
                .cabinet(cabinet).medicineName("Aspirin").quantity(new BigDecimal("5")).build();
        conflict.setId(40L);

        when(cabinetRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(cabinet));
        when(medicineRepository.findByIdForUpdate(30L)).thenReturn(Optional.of(medicine));
        when(medicineRepository.findByCabinetIdAndMedicineNameIgnoreCase(10L, "Aspirin"))
                .thenReturn(Optional.of(conflict));

        assertThrows(BadRequestException.class, () -> service.updateMedicine(
                10L, 30L, CabinetMedicineUpdateRequest.builder().medicineName("  Aspirin  ").build()));

        verify(medicineRepository, never()).save(any());
    }

    @Test
    void updateMedicineToSameNameRemainsValid() {
        Family family = new Family();
        family.setId(20L);
        MedicineCabinet cabinet = MedicineCabinet.builder().family(family).build();
        cabinet.setId(10L);
        CabinetMedicine medicine = CabinetMedicine.builder()
                .cabinet(cabinet).medicineName("Paracetamol").quantity(new BigDecimal("2")).build();
        medicine.setId(30L);

        when(cabinetRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(cabinet));
        when(medicineRepository.findByIdForUpdate(30L)).thenReturn(Optional.of(medicine));
        when(medicineRepository.save(medicine)).thenReturn(medicine);

        service.updateMedicine(10L, 30L, CabinetMedicineUpdateRequest.builder()
                .medicineName("paracetamol").build());

        verify(medicineRepository).save(medicine);
        assertEquals("paracetamol", medicine.getMedicineName());
    }

    @Test
    void addMedicineRejectsPastExpiryDateBeforeLookup() {
        Family family = new Family();
        family.setId(20L);
        MedicineCabinet cabinet = MedicineCabinet.builder().family(family).build();
        cabinet.setId(10L);

        when(cabinetRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(cabinet));

        assertThrows(BadRequestException.class, () -> service.addMedicine(10L, CabinetMedicineRequest.builder()
                .medicineName("Paracetamol")
                .quantity(new BigDecimal("1"))
                .expiryDate(LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).minusDays(1))
                .build()));

        verify(medicineRepository, never()).findByCabinetIdAndMedicineNameIgnoreCase(any(), any());
        verify(medicineRepository, never()).save(any());
    }

    @Test
    void updateMedicineRejectsPastExpiryDateBeforeLookup() {
        Family family = new Family();
        family.setId(20L);
        MedicineCabinet cabinet = MedicineCabinet.builder().family(family).build();
        cabinet.setId(10L);

        when(cabinetRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(cabinet));

        assertThrows(BadRequestException.class, () -> service.updateMedicine(10L, 30L,
                CabinetMedicineUpdateRequest.builder()
                        .expiryDate(LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).minusDays(1))
                        .build()));

        verify(medicineRepository, never()).findByIdForUpdate(30L);
        verify(medicineRepository, never()).save(any());
    }

    @Test
    void addMedicineRejectsQuantityAboveDatabasePrecision() {
        Family family = new Family();
        family.setId(20L);
        MedicineCabinet cabinet = MedicineCabinet.builder().family(family).build();
        cabinet.setId(10L);

        when(cabinetRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(cabinet));

        assertThrows(BadRequestException.class, () -> service.addMedicine(10L,
                CabinetMedicineRequest.builder()
                        .medicineName("Paracetamol")
                        .quantity(new BigDecimal("1000000000.000"))
                        .build()));

        verify(medicineRepository, never()).findByCabinetIdAndMedicineNameIgnoreCase(any(), any());
        verify(medicineRepository, never()).save(any());
    }

    @Test
    void expiredFilterUsesVietnamBusinessDateWhenJvmIsUtc() {
        Family family = new Family();
        family.setId(20L);
        MedicineCabinet cabinet = MedicineCabinet.builder().family(family).build();
        cabinet.setId(10L);
        LocalDate expectedDate = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));

        when(cabinetRepository.findById(10L)).thenReturn(Optional.of(cabinet));
        when(medicineRepository.findByCabinetIdAndExpiryDateBefore(10L, expectedDate))
                .thenReturn(Collections.emptyList());

        TimeZone originalTimeZone = TimeZone.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
            service.getMedicines(10L, "expired");
        } finally {
            TimeZone.setDefault(originalTimeZone);
        }

        verify(medicineRepository).findByCabinetIdAndExpiryDateBefore(10L, expectedDate);
    }

    @Test
    void newMedicineDefaultAddedDateUsesVietnamBusinessDateWhenJvmIsUtc() {
        LocalDate expectedDate = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
        TimeZone originalTimeZone = TimeZone.getDefault();

        try {
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
            CabinetMedicine medicine = CabinetMedicine.builder()
                    .medicineName("Test medicine")
                    .quantity(new BigDecimal("1"))
                    .build();

            assertEquals(expectedDate, medicine.getAddedDate());
        } finally {
            TimeZone.setDefault(originalTimeZone);
        }
    }
}
