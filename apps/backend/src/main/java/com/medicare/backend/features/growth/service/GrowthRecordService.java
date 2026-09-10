package com.medicare.backend.features.growth.service;

import com.medicare.backend.core.api.PageResponse;
import com.medicare.backend.features.growth.dto.request.GrowthRecordCreateRequest;
import com.medicare.backend.features.growth.dto.response.GrowthChartResponse;
import com.medicare.backend.features.growth.dto.response.GrowthRecordResponse;

import java.util.List;

public interface GrowthRecordService {
    GrowthRecordResponse addRecord(Long profileId, GrowthRecordCreateRequest request);
    List<GrowthRecordResponse> getGrowthRecords(Long profileId);
    List<GrowthRecordResponse> getGrowthRecords(Long profileId, int page, int size);
    PageResponse<GrowthRecordResponse> getGrowthRecordsPage(Long profileId, int page, int size);
    List<GrowthChartResponse> getGrowthChartData(Long profileId);
    PageResponse<GrowthChartResponse> getGrowthChartDataPage(Long profileId, int page, int size);
}
