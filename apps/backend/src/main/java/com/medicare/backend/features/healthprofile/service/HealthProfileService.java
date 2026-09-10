package com.medicare.backend.features.healthprofile.service;

import com.medicare.backend.features.healthprofile.dto.request.HealthProfileCreateRequest;
import com.medicare.backend.features.healthprofile.dto.request.HealthProfileUpdateRequest;
import com.medicare.backend.features.healthprofile.dto.request.HealthProfileFullUpdateRequest;
import com.medicare.backend.features.healthprofile.dto.request.MedicalInfoUpdateRequest;
import com.medicare.backend.features.healthprofile.dto.response.HealthProfileResponse;
import com.medicare.backend.core.api.PageResponse;
import org.springframework.data.domain.Pageable;

import java.util.List;

public interface HealthProfileService {
    HealthProfileResponse createHealthProfile(Long userId, HealthProfileCreateRequest request);
    HealthProfileResponse createDependentProfile(Long userId, com.medicare.backend.features.healthprofile.dto.request.CreateDependentRequest request);
    List<HealthProfileResponse> getFamilyHealthProfiles(Long familyId);
    PageResponse<HealthProfileResponse> getFamilyHealthProfilesPage(Long familyId, Pageable pageable);
    HealthProfileResponse getHealthProfileById(Long id);
    HealthProfileResponse updateHealthProfile(Long id, HealthProfileUpdateRequest request);
    HealthProfileResponse updateFullHealthProfile(Long id, HealthProfileFullUpdateRequest request);
    void deleteHealthProfile(Long id);
    HealthProfileResponse updateMedicalInfo(Long id, MedicalInfoUpdateRequest request);
    HealthProfileResponse getMyHealthProfile(Long userId);
}
