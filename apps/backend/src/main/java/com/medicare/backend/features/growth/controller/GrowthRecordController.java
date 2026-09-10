package com.medicare.backend.features.growth.controller;

import com.medicare.backend.core.api.ApiResponse;
import com.medicare.backend.core.api.PageResponse;
import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.features.growth.dto.request.GrowthRecordCreateRequest;
import com.medicare.backend.features.growth.dto.response.GrowthChartResponse;
import com.medicare.backend.features.growth.dto.response.GrowthRecordResponse;
import com.medicare.backend.features.growth.service.GrowthRecordService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/health-profiles/{id}")
@RequiredArgsConstructor
@org.springframework.security.access.prepost.PreAuthorize("hasAnyRole('USER', 'DOCTOR', 'ADMIN')")
public class GrowthRecordController {

    private final GrowthRecordService growthRecordService;

    @PostMapping("/growth-records")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<GrowthRecordResponse> addGrowthRecord(
            @PathVariable("id") Long id,
            @Valid @RequestBody GrowthRecordCreateRequest request) {

        GrowthRecordResponse response = growthRecordService.addRecord(id, request);
        return ApiResponse.success("Thêm chỉ số tăng trưởng thành công", response);
    }

    @GetMapping("/growth-records")
    public ApiResponse<?> getGrowthRecords(
            @PathVariable("id") Long id,
            @RequestParam(value = "page", required = false) Integer page,
            @RequestParam(value = "size", required = false) Integer size) {

        if (page == null && size == null) {
            List<GrowthRecordResponse> response = growthRecordService.getGrowthRecords(id);
            return ApiResponse.success("Lấy lịch sử tăng trưởng thành công", response);
        }

        if (page == null || size == null) {
            throw new BadRequestException("Phải cung cấp cả page và size khi phân trang");
        }

        PageResponse<GrowthRecordResponse> response = growthRecordService.getGrowthRecordsPage(id, page, size);
        return ApiResponse.success("Lấy lịch sử tăng trưởng thành công", response);
    }

    @GetMapping("/growth-chart")
    public ApiResponse<List<GrowthChartResponse>> getGrowthChartData(
            @PathVariable("id") Long id) {

        List<GrowthChartResponse> response = growthRecordService.getGrowthChartData(id);
        return ApiResponse.success("Lấy dữ liệu biểu đồ tăng trưởng thành công", response);
    }

    @GetMapping("/growth-chart/v2")
    public ApiResponse<PageResponse<GrowthChartResponse>> getGrowthChartDataPage(
            @PathVariable("id") Long id,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "100") int size) {

        PageResponse<GrowthChartResponse> response = growthRecordService.getGrowthChartDataPage(id, page, size);
        return ApiResponse.success("Lấy dữ liệu biểu đồ tăng trưởng thành công", response);
    }
}
