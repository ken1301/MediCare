package com.medicare.backend.features.family.controller;

import com.medicare.backend.core.api.ApiResponse;
import com.medicare.backend.core.api.PageResponse;
import com.medicare.backend.features.family.dto.request.CreateFamilyRequest;
import com.medicare.backend.features.family.dto.request.InviteMemberRequest;
import com.medicare.backend.features.family.dto.request.JoinFamilyByCodeRequest;
import com.medicare.backend.features.family.dto.request.UpdateRoleRequest;
import com.medicare.backend.features.family.dto.request.TransferOwnershipRequest;
import com.medicare.backend.features.family.dto.response.FamilyDetailResponse;
import com.medicare.backend.features.family.dto.response.FamilyJoinCodeResponse;
import com.medicare.backend.features.family.dto.response.FamilyResponse;
import com.medicare.backend.features.family.dto.response.FamilySummaryResponse;
import com.medicare.backend.features.family.enums.FamilyRole;
import com.medicare.backend.features.family.service.FamilyService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.HttpStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/families")
@RequiredArgsConstructor
@Tag(name = "Family", description = "Family management")
@SecurityRequirement(name = "bearerAuth")
@org.springframework.security.access.prepost.PreAuthorize("hasAnyRole('USER', 'DOCTOR', 'ADMIN')")
public class FamilyController {

    private final FamilyService familyService;

    @GetMapping
    @Operation(summary = "Get current user's primary family (legacy — prefer /my-list)")
    public ApiResponse<FamilyDetailResponse> getMyFamily() {
        return ApiResponse.success(familyService.getMyFamily());
    }

    @GetMapping("/my-list")
    @Operation(summary = "Get all families the current user belongs to")
    public ApiResponse<List<FamilySummaryResponse>> getMyFamilies() {
        return ApiResponse.success(familyService.getMyFamilies());
    }

    @GetMapping("/my-list/v2")
    @Operation(summary = "Get all families the current user belongs to with pagination")
    public ApiResponse<PageResponse<FamilySummaryResponse>> getMyFamiliesPage(
            @PageableDefault(size = 30, sort = {"joinedAt", "id"}, direction = Sort.Direction.ASC)
            Pageable pageable) {
        return ApiResponse.success(familyService.getMyFamiliesPage(pageable));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a new family")
    public ApiResponse<FamilyResponse> createFamily(@Valid @RequestBody CreateFamilyRequest request) {
        return ApiResponse.success("Tạo gia đình thành công", familyService.createFamily(request));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get family details")
    public ApiResponse<FamilyDetailResponse> getFamilyById(@PathVariable("id") Long id) {
        return ApiResponse.success(familyService.getFamilyById(id));
    }

    @PostMapping("/{id}/invitations")
    @Operation(summary = "Invite a member by email")
    public ApiResponse<Void> inviteMember(
            @PathVariable("id") Long id,
            @Valid @RequestBody InviteMemberRequest request) {
        familyService.inviteMember(id, request);
        return ApiResponse.success("Đã gửi lời mời gia đình", null);
    }

    @PutMapping("/{id}/members/{memberId}/role")
    @Operation(summary = "Update a family member role")
    public ApiResponse<Void> updateMemberRole(
            @PathVariable("id") Long id,
            @PathVariable("memberId") Long memberId,
            @Valid @RequestBody UpdateRoleRequest request) {
        familyService.updateMemberRole(id, memberId, request);
        return ApiResponse.success("Cập nhật vai trò thành viên thành công", null);
    }

    @DeleteMapping("/{id}/members/me")
    @Operation(summary = "Leave a family")
    public ApiResponse<Void> leaveFamily(@PathVariable("id") Long id) {
        familyService.leaveFamily(id);
        return ApiResponse.success("Đã rời gia đình", null);
    }

    @DeleteMapping("/{id}/members/{memberId}")
    @Operation(summary = "Remove a family member")
    public ApiResponse<Void> removeMember(
            @PathVariable("id") Long id,
            @PathVariable("memberId") Long memberId) {
        familyService.removeMember(id, memberId);
        return ApiResponse.success("Đã xóa thành viên khỏi gia đình", null);
    }

    @PostMapping("/{id}/ownership/transfer")
    @Operation(summary = "Transfer family ownership")
    public ApiResponse<Void> transferOwnership(
            @PathVariable("id") Long id,
            @Valid @RequestBody TransferOwnershipRequest request) {
        familyService.transferOwnership(id, request);
        return ApiResponse.success("Đã chuyển quyền chủ gia đình", null);
    }

    @DeleteMapping("/{id}/invitations/{invitationId}")
    @Operation(summary = "Cancel a pending family invitation")
    public ApiResponse<Void> cancelInvitation(
            @PathVariable("id") Long id,
            @PathVariable("invitationId") Long invitationId) {
        familyService.cancelInvitation(id, invitationId);
        return ApiResponse.success("Đã hủy lời mời gia đình", null);
    }

    @GetMapping("/join-code")
    @Operation(summary = "Get current family's join code")
    public ApiResponse<FamilyJoinCodeResponse> getJoinCode() {
        return ApiResponse.success(familyService.getJoinCode());
    }

    @PostMapping("/join-code/rotate")
    @Operation(summary = "Rotate current family's join code")
    public ApiResponse<FamilyJoinCodeResponse> rotateJoinCode() {
        return ApiResponse.success(familyService.rotateJoinCode());
    }

    @PostMapping("/join-by-code")
    @Operation(summary = "Join a family by code")
    public ApiResponse<FamilyDetailResponse> joinByCode(@Valid @RequestBody JoinFamilyByCodeRequest request) {
        return ApiResponse.success(familyService.joinByCode(request));
    }

    @PostMapping(value = "/join-by-qr", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Join a family by QR image")
    public ApiResponse<FamilyDetailResponse> joinByQr(
            @RequestPart("image") MultipartFile image,
            @RequestParam(value = "role", required = false) FamilyRole role) {
        return ApiResponse.success(familyService.joinByQr(image, role));
    }
}
