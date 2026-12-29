package com.medicare.backend.features.careagent.controller;

import com.medicare.backend.core.api.ApiResponse;
import com.medicare.backend.features.careagent.CareAgentFeature;
import com.medicare.backend.features.careagent.check.PrescriptionCheckResult;
import com.medicare.backend.features.careagent.check.PrescriptionCheckService;
import com.medicare.backend.features.careagent.dto.PrescriptionCheckRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('USER', 'DOCTOR', 'ADMIN')")
public class PrescriptionCheckController {

    private final CareAgentFeature feature;
    private final PrescriptionCheckService checks;

    @PostMapping("/health-profiles/{profileId}/prescription-checks")
    public ApiResponse<PrescriptionCheckResult> check(
            @PathVariable("profileId") Long profileId, @Valid @RequestBody PrescriptionCheckRequest request) {
        feature.requireEnabled();
        return ApiResponse.success(checks.check(profileId, request.medicineNames()));
    }
}
