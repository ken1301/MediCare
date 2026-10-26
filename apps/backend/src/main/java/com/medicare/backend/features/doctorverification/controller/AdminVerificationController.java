package com.medicare.backend.features.doctorverification.controller;

import com.medicare.backend.core.api.ApiResponse;
import com.medicare.backend.core.api.PageResponse;
import com.medicare.backend.features.doctorverification.dto.request.ApproveDoctorVerificationRequest;
import com.medicare.backend.features.doctorverification.dto.request.RejectDoctorVerificationRequest;
import com.medicare.backend.features.doctorverification.dto.response.DoctorSummaryResponse;
import com.medicare.backend.features.doctorverification.dto.response.DoctorVerificationResponse;
import com.medicare.backend.features.doctorverification.service.DoctorVerificationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/admin/doctor-verifications")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class AdminVerificationController {

    private final DoctorVerificationService doctorVerificationService;

    @GetMapping("/pending")
    public ApiResponse<List<DoctorVerificationResponse>> getPendingRequests() {
        return ApiResponse.success(doctorVerificationService.getPendingRequests());
    }

    @GetMapping("/pending/v2")
    public ApiResponse<PageResponse<DoctorVerificationResponse>> getPendingRequestsPage(
            @PageableDefault(size = 30, sort = {"createdAt", "id"}, direction = Sort.Direction.ASC)
            Pageable pageable) {
        return ApiResponse.success(doctorVerificationService.getPendingRequestsPage(pageable));
    }

    @PatchMapping("/{id}/approve")
    public ApiResponse<DoctorVerificationResponse> approveRequest(
            @PathVariable("id") Long id,
            @Valid @RequestBody ApproveDoctorVerificationRequest request) {
        return ApiResponse.success("Đã phê duyệt hồ sơ bác sĩ", doctorVerificationService.approveRequest(id, request));
    }

    @PatchMapping("/{id}/reject")
    public ApiResponse<DoctorVerificationResponse> rejectRequest(
            @PathVariable("id") Long id,
            @Valid @RequestBody RejectDoctorVerificationRequest request) {
        return ApiResponse.success("Đã từ chối hồ sơ bác sĩ", doctorVerificationService.rejectRequest(id, request));
    }

    @GetMapping("/doctors")
    public ApiResponse<List<DoctorSummaryResponse>> getAllDoctors() {
        return ApiResponse.success(doctorVerificationService.getAllDoctors());
    }

    @GetMapping("/doctors/v2")
    public ApiResponse<PageResponse<DoctorSummaryResponse>> getAllDoctorsPage(
            @PageableDefault(size = 30, sort = {"createdAt", "id"}, direction = Sort.Direction.DESC)
            Pageable pageable) {
        return ApiResponse.success(doctorVerificationService.getAllDoctorsPage(pageable));
    }

    @PatchMapping("/doctors/{userId}/revoke")
    @ResponseStatus(HttpStatus.OK)
    public ApiResponse<Void> revokeDoctor(@PathVariable("userId") Long userId) {
        doctorVerificationService.revokeDoctorRights(userId);
        return ApiResponse.success("Đã thu hồi quyền bác sĩ", null);
    }
}
