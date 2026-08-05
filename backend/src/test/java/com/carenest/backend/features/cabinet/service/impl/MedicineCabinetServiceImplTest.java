package com.carenest.backend.features.cabinet.service.impl;

import com.carenest.backend.core.exception.BadRequestException;
import com.carenest.backend.features.cabinet.dto.request.CabinetMedicineUpdateRequest;
import com.carenest.backend.features.cabinet.dto.request.CabinetMedicineRequest;
import com.carenest.backend.features.cabinet.entity.CabinetMedicine;
import com.carenest.backend.features.cabinet.entity.MedicineCabinet;
import com.carenest.backend.features.cabinet.mapper.CabinetMapper;
import com.carenest.backend.features.cabinet.repository.CabinetMedicineRepository;
import com.carenest.backend.features.cabinet.repository.MedicineCabinetRepository;
import com.carenest.backend.features.family.entity.Family;
import com.carenest.backend.features.family.repository.FamilyRepository;
import com.carenest.backend.features.family.util.FamilySecurityUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collections;
import java.util.TimeZone;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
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

    @InjectMocks
    private MedicineCabinetServiceImpl service;

    @Test
    void addMedicineLocksCabinetBeforeMergingSameMedicine() {
        Family family = new Family();
        family.setId(20L);
        MedicineCabinet cabinet = MedicineCabinet.builder().family(family).build();
        cabinet.setId(10L);
        CabinetMedicine existing = CabinetMedicine.builder()
                .cabinet(cabinet)
                .medicineName("Paracetamol")
                .quantity(2)
                .build();

        when(cabinetRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(cabinet));
        when(medicineRepository.findByCabinetIdAndMedicineNameIgnoreCase(10L, "paracetamol"))
                .thenReturn(Optional.of(existing));
        when(medicineRepository.save(existing)).thenReturn(existing);

        service.addMedicine(10L, CabinetMedicineRequest.builder()
                .medicineName("paracetamol")
                .quantity(5)
                .build());

        verify(cabinetRepository).findByIdForUpdate(10L);
        verify(cabinetRepository, never()).findById(10L);
        assertEquals(7, existing.getQuantity());
        verify(medicineRepository).save(existing);
    }

    @Test
    void updateMedicineLocksCabinetBeforeChecking() {
        Family family = new Family();
        family.setId(20L);
        MedicineCabinet cabinet = MedicineCabinet.builder().family(family).build();
        cabinet.setId(10L);
        CabinetMedicine medicine = CabinetMedicine.builder()
                .cabinet(cabinet).medicineName("Paracetamol").quantity(2).build();
        medicine.setId(30L);

        when(cabinetRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(cabinet));
        when(medicineRepository.findById(30L)).thenReturn(Optional.of(medicine));
        when(medicineRepository.save(medicine)).thenReturn(medicine);

        service.updateMedicine(10L, 30L, CabinetMedicineUpdateRequest.builder().quantity(5).build());

        verify(cabinetRepository).findByIdForUpdate(10L);
        verify(cabinetRepository, never()).findById(10L);
        verify(medicineRepository).save(medicine);
    }

    @Test
    void updateMedicineRejectsRenameToExistingMedicine() {
        Family family = new Family();
        family.setId(20L);
        MedicineCabinet cabinet = MedicineCabinet.builder().family(family).build();
        cabinet.setId(10L);
        CabinetMedicine medicine = CabinetMedicine.builder()
                .cabinet(cabinet).medicineName("Paracetamol").quantity(2).build();
        medicine.setId(30L);
        CabinetMedicine conflict = CabinetMedicine.builder()
                .cabinet(cabinet).medicineName("Aspirin").quantity(5).build();
        conflict.setId(40L);

        when(cabinetRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(cabinet));
        when(medicineRepository.findById(30L)).thenReturn(Optional.of(medicine));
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
                .cabinet(cabinet).medicineName("Paracetamol").quantity(2).build();
        medicine.setId(30L);

        when(cabinetRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(cabinet));
        when(medicineRepository.findById(30L)).thenReturn(Optional.of(medicine));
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
                .quantity(1)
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

        verify(medicineRepository, never()).findById(30L);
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
                    .quantity(1)
                    .build();

            assertEquals(expectedDate, medicine.getAddedDate());
        } finally {
            TimeZone.setDefault(originalTimeZone);
        }
    }
}
