package com.medicare.backend.features.cabinet.controller;

import com.medicare.backend.core.api.ApiResponse;
import com.medicare.backend.core.api.PageResponse;
import com.medicare.backend.features.cabinet.dto.request.CabinetCreateRequest;
import com.medicare.backend.features.cabinet.dto.request.CabinetMedicineRequest;
import com.medicare.backend.features.cabinet.dto.request.CabinetMedicineUpdateRequest;
import com.medicare.backend.features.cabinet.dto.response.CabinetMedicineResponse;
import com.medicare.backend.features.cabinet.dto.response.MedicineCabinetResponse;
import com.medicare.backend.features.cabinet.service.MedicineCabinetService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;

import java.util.List;

@RestController
@RequestMapping("")
@RequiredArgsConstructor
@org.springframework.security.access.prepost.PreAuthorize("hasAnyRole('USER', 'DOCTOR', 'ADMIN')")
public class MedicineCabinetController {

    private final MedicineCabinetService medicineCabinetService;

    @PostMapping("/cabinets")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<MedicineCabinetResponse> createCabinet(@Valid @RequestBody CabinetCreateRequest request) {
        MedicineCabinetResponse response = medicineCabinetService.createCabinet(request);
        return ApiResponse.success("Tạo tủ thuốc thành công", response);
    }

    @GetMapping("/families/{familyId}/cabinets")
    public ApiResponse<MedicineCabinetResponse> getFamilyCabinet(@PathVariable("familyId") Long familyId) {
        MedicineCabinetResponse response = medicineCabinetService.getFamilyCabinet(familyId);
        return ApiResponse.success("Lấy tủ thuốc gia đình thành công", response);
    }

    @PostMapping("/cabinets/{id}/medicines")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<CabinetMedicineResponse> addMedicine(
            @PathVariable("id") Long id,
            @Valid @RequestBody CabinetMedicineRequest request,
            @RequestHeader(name = "X-Idempotency-Key", required = false) String idempotencyKey) {
        CabinetMedicineResponse response = medicineCabinetService.addMedicine(id, request, idempotencyKey);
        return ApiResponse.success("Đã thêm thuốc vào tủ thuốc", response);
    }

    @PutMapping("/cabinets/{id}/medicines/{medicineId}")
    public ApiResponse<CabinetMedicineResponse> updateMedicine(
            @PathVariable("id") Long id,
            @PathVariable("medicineId") Long medicineId,
            @Valid @RequestBody CabinetMedicineUpdateRequest request) {
        CabinetMedicineResponse response = medicineCabinetService.updateMedicine(id, medicineId, request);
        return ApiResponse.success("Cập nhật thuốc thành công", response);
    }

    @DeleteMapping("/cabinets/{id}/medicines/{medicineId}")
    public ApiResponse<Void> removeMedicine(
            @PathVariable("id") Long id,
            @PathVariable("medicineId") Long medicineId) {
        medicineCabinetService.removeMedicine(id, medicineId);
        return ApiResponse.success("Đã xóa thuốc khỏi tủ thuốc", null);
    }

    @GetMapping("/cabinets/{id}/medicines")
    public ApiResponse<List<CabinetMedicineResponse>> getMedicines(
            @PathVariable("id") Long id,
            @RequestParam(name = "status", required = false, defaultValue = "all") String status) {
        List<CabinetMedicineResponse> responses = medicineCabinetService.getMedicines(id, status);
        return ApiResponse.success("Lấy danh sách thuốc thành công", responses);
    }

    @GetMapping("/cabinets/{id}/medicines/v2")
    public ApiResponse<PageResponse<CabinetMedicineResponse>> getMedicinesPage(
            @PathVariable("id") Long id,
            @RequestParam(name = "status", required = false, defaultValue = "all") String status,
            @PageableDefault(size = 50, sort = {"medicineName", "id"}, direction = Sort.Direction.ASC)
            Pageable pageable) {
        return ApiResponse.success(medicineCabinetService.getMedicinesPage(id, status, pageable));
    }
}
