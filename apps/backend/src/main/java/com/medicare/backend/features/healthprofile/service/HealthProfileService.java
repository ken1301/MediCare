package com.medicare.backend.features.healthprofile.service;

import com.medicare.backend.features.healthprofile.dto.request.HealthProfileCreateRequest;
import com.medicare.backend.features.healthprofile.dto.request.HealthProfileUpdateRequest;
import com.medicare.backend.features.healthprofile.dto.request.HealthProfileFullUpdateRequest;
import com.medicare.backend.features.healthprofile.dto.request.MedicalInfoUpdateRequest;
import com.medicare.backend.features.healthprofile.dto.response.HealthProfileResponse;

import java.util.List;

public interface HealthProfileService {
    HealthProfileResponse createHealthProfile(Long userId, HealthProfileCreateRequest request);
    HealthProfileResponse createDependentProfile(Long userId, com.medicare.backend.features.healthprofile.dto.request.CreateDependentRequest request);
    List<HealthProfileResponse> getFamilyHealthProfiles(Long familyId);
    HealthProfileResponse getHealthProfileById(Long id);
    HealthProfileResponse updateHealthProfile(Long id, HealthProfileUpdateRequest request);
    HealthProfileResponse updateFullHealthProfile(Long id, HealthProfileFullUpdateRequest request);
    void deleteHealthProfile(Long id);
    HealthProfileResponse updateMedicalInfo(Long id, MedicalInfoUpdateRequest request);
    HealthProfileResponse getMyHealthProfile(Long userId);
}
