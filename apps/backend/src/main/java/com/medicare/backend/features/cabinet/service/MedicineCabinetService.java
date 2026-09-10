package com.medicare.backend.features.cabinet.service;

import com.medicare.backend.core.api.PageResponse;
import com.medicare.backend.features.cabinet.dto.request.CabinetCreateRequest;
import com.medicare.backend.features.cabinet.dto.request.CabinetMedicineRequest;
import com.medicare.backend.features.cabinet.dto.request.CabinetMedicineUpdateRequest;
import com.medicare.backend.features.cabinet.dto.response.CabinetMedicineResponse;
import com.medicare.backend.features.cabinet.dto.response.MedicineCabinetResponse;
import org.springframework.data.domain.Pageable;

import java.util.List;

public interface MedicineCabinetService {
    MedicineCabinetResponse createCabinet(CabinetCreateRequest request);
    MedicineCabinetResponse getFamilyCabinet(Long familyId);
    CabinetMedicineResponse addMedicine(Long cabinetId, CabinetMedicineRequest request);
    CabinetMedicineResponse addMedicine(Long cabinetId, CabinetMedicineRequest request, String idempotencyKey);
    CabinetMedicineResponse updateMedicine(Long cabinetId, Long medicineId, CabinetMedicineUpdateRequest request);
    void removeMedicine(Long cabinetId, Long medicineId);
    List<CabinetMedicineResponse> getMedicines(Long cabinetId, String status);
    PageResponse<CabinetMedicineResponse> getMedicinesPage(Long cabinetId, String status, Pageable pageable);
}
