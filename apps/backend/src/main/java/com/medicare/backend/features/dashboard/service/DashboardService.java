package com.medicare.backend.features.dashboard.service;

import com.medicare.backend.features.dashboard.dto.response.DashboardResponse;

public interface DashboardService {
    DashboardResponse getDashboardOverview(Long familyId, Long profileId);
}
