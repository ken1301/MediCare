package com.medicare.backend.features.healthprofile.controller;

import com.medicare.backend.core.api.ApiResponse;
import com.medicare.backend.features.careagent.CareAgentFeature;
import com.medicare.backend.features.healthprofile.dto.request.UpdateDrugAllergiesRequest;
import com.medicare.backend.features.healthprofile.dto.response.DrugAllergiesResponse;
import com.medicare.backend.features.healthprofile.service.DrugAllergyService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/health-profiles/{profileId}/drug-allergies")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('USER', 'DOCTOR', 'ADMIN')")
public class DrugAllergyController {

    private final CareAgentFeature feature;
    private final DrugAllergyService drugAllergyService;

    @GetMapping
    public ApiResponse<DrugAllergiesResponse> get(@PathVariable("profileId") Long profileId) {
        feature.requireEnabled();
        return ApiResponse.success(drugAllergyService.get(profileId));
    }

    @PutMapping
    public ApiResponse<DrugAllergiesResponse> update(
            @PathVariable("profileId") Long profileId, @RequestBody UpdateDrugAllergiesRequest request) {
        feature.requireEnabled();
        return ApiResponse.success("Đã lưu dị ứng thuốc.", drugAllergyService.update(profileId, request));
    }
}
