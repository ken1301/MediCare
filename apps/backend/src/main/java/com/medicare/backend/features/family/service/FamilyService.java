package com.medicare.backend.features.family.service;

import com.medicare.backend.core.api.PageResponse;
import com.medicare.backend.features.family.dto.request.CreateFamilyRequest;
import com.medicare.backend.features.family.dto.request.InviteMemberRequest;
import com.medicare.backend.features.family.dto.request.JoinFamilyByCodeRequest;
import com.medicare.backend.features.family.dto.request.UpdateInvitationRequest;
import com.medicare.backend.features.family.dto.request.UpdateRoleRequest;
import com.medicare.backend.features.family.dto.request.TransferOwnershipRequest;
import com.medicare.backend.features.family.dto.response.FamilyDetailResponse;
import com.medicare.backend.features.family.dto.response.FamilyInvitationResponse;
import com.medicare.backend.features.family.dto.response.FamilyJoinCodeResponse;
import com.medicare.backend.features.family.dto.response.FamilyResponse;
import com.medicare.backend.features.family.dto.response.FamilySummaryResponse;
import com.medicare.backend.features.family.enums.FamilyRole;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.data.domain.Pageable;

import java.util.List;

public interface FamilyService {

    FamilyDetailResponse getMyFamily();

    /** Returns all families the current user belongs to (multi-family support). */
    List<FamilySummaryResponse> getMyFamilies();

    PageResponse<FamilySummaryResponse> getMyFamiliesPage(Pageable pageable);

    FamilyResponse createFamily(CreateFamilyRequest request);

    FamilyDetailResponse getFamilyById(Long id);

    void inviteMember(Long familyId, InviteMemberRequest request);

    List<FamilyInvitationResponse> getReceivedInvitations();

    PageResponse<FamilyInvitationResponse> getReceivedInvitationsPage(Pageable pageable);

    List<FamilyInvitationResponse> getSentInvitations();

    PageResponse<FamilyInvitationResponse> getSentInvitationsPage(Pageable pageable);

    void handleInvitation(Long invitationId, UpdateInvitationRequest request);

    FamilyJoinCodeResponse getJoinCode();

    FamilyJoinCodeResponse rotateJoinCode();

    FamilyDetailResponse joinByCode(JoinFamilyByCodeRequest request);

    FamilyDetailResponse joinByQr(MultipartFile image, FamilyRole role);

    void updateMemberRole(Long familyId, Long memberId, UpdateRoleRequest request);

    void leaveFamily(Long familyId);

    void removeMember(Long familyId, Long memberId);

    void transferOwnership(Long familyId, TransferOwnershipRequest request);

    void cancelInvitation(Long familyId, Long invitationId);
}
