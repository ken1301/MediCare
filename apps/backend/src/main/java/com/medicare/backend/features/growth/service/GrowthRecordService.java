package com.medicare.backend.features.growth.service;

import com.medicare.backend.features.growth.dto.request.GrowthRecordCreateRequest;
import com.medicare.backend.features.growth.dto.response.GrowthChartResponse;
import com.medicare.backend.features.growth.dto.response.GrowthRecordResponse;

import java.util.List;

public interface GrowthRecordService {
    GrowthRecordResponse addRecord(Long profileId, GrowthRecordCreateRequest request);
    List<GrowthRecordResponse> getGrowthRecords(Long profileId);
    List<GrowthChartResponse> getGrowthChartData(Long profileId);
}
