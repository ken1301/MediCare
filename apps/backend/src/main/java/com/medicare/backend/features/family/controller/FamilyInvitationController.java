package com.medicare.backend.features.family.controller;

import com.medicare.backend.core.api.ApiResponse;
import com.medicare.backend.core.api.PageResponse;
import com.medicare.backend.features.family.dto.request.UpdateInvitationRequest;
import com.medicare.backend.features.family.dto.response.FamilyInvitationResponse;
import com.medicare.backend.features.family.service.FamilyService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;

import java.util.List;

@RestController
@RequestMapping("/invitations")
@RequiredArgsConstructor
@Tag(name = "Family Invitation", description = "Family invitation management")
@SecurityRequirement(name = "bearerAuth")
@org.springframework.security.access.prepost.PreAuthorize("hasAnyRole('USER', 'DOCTOR', 'ADMIN')")
public class FamilyInvitationController {

    private final FamilyService familyService;

    @GetMapping("/received")
    @Operation(summary = "Get received family invitations")
    public ApiResponse<List<FamilyInvitationResponse>> getReceivedInvitations() {
        return ApiResponse.success(familyService.getReceivedInvitations());
    }

    @GetMapping("/received/v2")
    @Operation(summary = "Get received family invitations with pagination")
    public ApiResponse<PageResponse<FamilyInvitationResponse>> getReceivedInvitationsPage(
            @PageableDefault(size = 30, sort = {"createdAt", "id"}, direction = Sort.Direction.DESC)
            Pageable pageable) {
        return ApiResponse.success(familyService.getReceivedInvitationsPage(pageable));
    }

    @GetMapping("/sent")
    @Operation(summary = "Get sent family invitations")
    public ApiResponse<List<FamilyInvitationResponse>> getSentInvitations() {
        return ApiResponse.success(familyService.getSentInvitations());
    }

    @GetMapping("/sent/v2")
    @Operation(summary = "Get sent family invitations with pagination")
    public ApiResponse<PageResponse<FamilyInvitationResponse>> getSentInvitationsPage(
            @PageableDefault(size = 30, sort = {"createdAt", "id"}, direction = Sort.Direction.DESC)
            Pageable pageable) {
        return ApiResponse.success(familyService.getSentInvitationsPage(pageable));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Accept or reject a family invitation")
    public ApiResponse<Void> handleInvitation(
            @PathVariable("id") Long id,
            @Valid @RequestBody UpdateInvitationRequest request) {
        familyService.handleInvitation(id, request);
        return ApiResponse.success("Đã xử lý lời mời gia đình", null);
    }
}
