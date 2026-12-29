package com.medicare.backend.features.careagent.controller;

import com.medicare.backend.core.api.ApiResponse;
import com.medicare.backend.features.careagent.CareAgentFeature;
import com.medicare.backend.features.careagent.draft.ActionDraftConfirmService;
import com.medicare.backend.features.careagent.draft.ActionDraftService;
import com.medicare.backend.features.careagent.dto.ActionDraftResponse;
import com.medicare.backend.features.careagent.dto.ConfirmActionDraftRequest;
import com.medicare.backend.features.careagent.dto.CreateActionDraftRequest;
import com.medicare.backend.features.family.context.FamilyRequestContext;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('USER', 'DOCTOR', 'ADMIN')")
public class ActionDraftController {

    private final CareAgentFeature feature;
    private final ActionDraftService drafts;
    private final ActionDraftConfirmService confirmations;

    @PostMapping("/health-profiles/{profileId}/action-drafts")
    public ApiResponse<ActionDraftResponse> create(
            @PathVariable("profileId") Long profileId, @Valid @RequestBody CreateActionDraftRequest request) {
        feature.requireEnabled();
        return ApiResponse.success(drafts.create(profileId, FamilyRequestContext.getFamilyId(), request));
    }

    @GetMapping("/action-drafts/{draftId}")
    public ApiResponse<ActionDraftResponse> get(@PathVariable("draftId") Long draftId) {
        feature.requireEnabled();
        return ApiResponse.success(drafts.get(draftId));
    }

    @PostMapping("/action-drafts/{draftId}/cancel")
    public ApiResponse<ActionDraftResponse> cancel(@PathVariable("draftId") Long draftId) {
        feature.requireEnabled();
        return ApiResponse.success(drafts.cancel(draftId));
    }

    @PostMapping("/action-drafts/{draftId}/confirm")
    public ApiResponse<ActionDraftResponse> confirm(
            @PathVariable("draftId") Long draftId, @Valid @RequestBody ConfirmActionDraftRequest request) {
        feature.requireEnabled();
        return ApiResponse.success(confirmations.confirm(draftId, request));
    }
}
