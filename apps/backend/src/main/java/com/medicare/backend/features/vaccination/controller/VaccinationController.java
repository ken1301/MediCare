package com.medicare.backend.features.vaccination.controller;

import com.medicare.backend.core.api.ApiResponse;
import com.medicare.backend.core.api.PageResponse;
import com.medicare.backend.features.vaccination.dto.request.AdministerDoseRequest;
import com.medicare.backend.features.vaccination.dto.request.CreateVaccinationRequest;
import com.medicare.backend.features.vaccination.dto.request.UpdateScheduledDoseRequest;
import com.medicare.backend.features.vaccination.dto.response.VaccinationRecordResponse;
import com.medicare.backend.features.vaccination.service.VaccinationService;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;

import java.util.List;

@RestController
@RequestMapping("")
@RequiredArgsConstructor
@Tag(name = "Vaccination", description = "Quản lý lịch tiêm chủng")
@SecurityRequirement(name = "bearerAuth")
@org.springframework.security.access.prepost.PreAuthorize("hasAnyRole('USER', 'DOCTOR', 'ADMIN')")
public class VaccinationController {

    private final VaccinationService vaccinationService;

    @PostMapping("/health-profiles/{profileId}/vaccinations")
    @ResponseStatus(HttpStatus.CREATED)
    @io.swagger.v3.oas.annotations.Operation(summary = "Tạo lịch tiêm chủng mới (Tự động sinh sẵn các mũi tiêm)")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "Tạo lịch tiêm chủng thành công"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Dữ liệu đầu vào không hợp lệ"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Không tìm thấy hồ sơ sức khỏe")
    })
    public com.medicare.backend.core.api.ApiResponse<VaccinationRecordResponse> createVaccinationPlan(
            @PathVariable("profileId") Long profileId,
            @Valid @RequestBody CreateVaccinationRequest request) {
        VaccinationRecordResponse response = vaccinationService.createVaccinationPlan(profileId, request);
        return ApiResponse.success("Tạo lịch tiêm chủng thành công", response);
    }

    @GetMapping("/health-profiles/{profileId}/vaccinations")
    @io.swagger.v3.oas.annotations.Operation(summary = "Lấy lịch sử tiêm chủng của một hồ sơ")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Lấy lịch sử thành công"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Không tìm thấy hồ sơ sức khỏe")
    })
    public com.medicare.backend.core.api.ApiResponse<List<VaccinationRecordResponse>> getVaccinationHistory(@PathVariable("profileId") Long profileId) {
        List<VaccinationRecordResponse> response = vaccinationService.getVaccinationHistory(profileId);
        return ApiResponse.success(response);
    }

    @GetMapping("/health-profiles/{profileId}/vaccinations/v2")
    @io.swagger.v3.oas.annotations.Operation(summary = "Lấy lịch sử tiêm chủng có phân trang")
    public ApiResponse<PageResponse<VaccinationRecordResponse>> getVaccinationHistoryPage(
            @PathVariable("profileId") Long profileId,
            @PageableDefault(size = 50, sort = {"createdAt", "id"}, direction = Sort.Direction.ASC)
            Pageable pageable) {
        return ApiResponse.success(vaccinationService.getVaccinationHistoryPage(profileId, pageable));
    }

    @PutMapping("/vaccination-doses/{doseId}")
    @io.swagger.v3.oas.annotations.Operation(summary = "Cập nhật lịch mũi tiêm chưa hoàn thành")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Cập nhật lịch thành công"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Mũi tiêm đã hoàn thành hoặc ngày không hợp lệ"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Không tìm thấy mũi tiêm")
    })
    public com.medicare.backend.core.api.ApiResponse<VaccinationRecordResponse> updateScheduledDose(
            @PathVariable("doseId") Long doseId,
            @Valid @RequestBody UpdateScheduledDoseRequest request) {
        VaccinationRecordResponse response = vaccinationService.updateScheduledDose(doseId, request);
        return ApiResponse.success("Cập nhật lịch mũi tiêm thành công", response);
    }

    @PutMapping("/vaccination-doses/{doseId}/administer")
    @io.swagger.v3.oas.annotations.Operation(summary = "Ghi nhận đã tiêm một mũi (Tự động tịnh tiến ngày cho các mũi sau)")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Cập nhật thành công"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Mũi tiêm đã được hoàn thành trước đó"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Không tìm thấy mũi tiêm")
    })
    public com.medicare.backend.core.api.ApiResponse<VaccinationRecordResponse> administerDose(
            @PathVariable("doseId") Long doseId,
            @Valid @RequestBody AdministerDoseRequest request) {
        VaccinationRecordResponse response = vaccinationService.administerDose(doseId, request);
        return ApiResponse.success("Cập nhật mũi tiêm thành công", response);
    }
}
