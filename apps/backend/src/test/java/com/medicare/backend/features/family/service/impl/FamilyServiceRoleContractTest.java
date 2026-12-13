package com.medicare.backend.features.family.service.impl;

import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.core.exception.DuplicateResourceException;
import com.medicare.backend.core.exception.ResourceNotFoundException;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.repository.UserRepository;
import com.medicare.backend.features.family.dto.request.CreateFamilyRequest;
import com.medicare.backend.features.family.dto.request.InviteMemberRequest;
import com.medicare.backend.features.family.dto.request.JoinFamilyByCodeRequest;
import com.medicare.backend.features.family.dto.request.TransferOwnershipRequest;
import com.medicare.backend.features.family.dto.request.UpdateRoleRequest;
import com.medicare.backend.features.family.dto.request.UpdateInvitationRequest;
import com.medicare.backend.features.family.context.FamilyRequestContext;
import com.medicare.backend.features.family.entity.Family;
import com.medicare.backend.features.family.entity.FamilyInvitation;
import com.medicare.backend.features.family.entity.FamilyLifecycleAuditLog;
import com.medicare.backend.features.family.entity.FamilyMember;
import com.medicare.backend.features.family.enums.FamilyLifecycleAction;
import com.medicare.backend.features.family.enums.FamilyRole;
import com.medicare.backend.features.family.enums.InvitationStatus;
import com.medicare.backend.features.family.mapper.FamilyMapper;
import com.medicare.backend.features.family.repository.FamilyInvitationRepository;
import com.medicare.backend.features.family.repository.FamilyLifecycleAuditLogRepository;
import com.medicare.backend.features.family.repository.FamilyMemberRepository;
import com.medicare.backend.features.family.repository.FamilyMemberCountProjection;
import com.medicare.backend.features.family.repository.FamilyRepository;
import com.medicare.backend.features.family.dto.response.FamilyDetailResponse;
import com.medicare.backend.features.family.dto.response.FamilyMemberResponse;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import com.medicare.backend.features.healthprofile.entity.ProfilePrivacyGrant;
import com.medicare.backend.features.healthprofile.enums.PrivacyAccessLevel;
import com.medicare.backend.features.healthprofile.repository.ProfilePrivacyGrantRepository;
import com.medicare.backend.features.healthprofile.repository.HealthProfileRepository;
import com.medicare.backend.features.notification.service.NotificationService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.lenient;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

@ExtendWith(MockitoExtension.class)
class FamilyServiceRoleContractTest {

    private static final long FAMILY_ID = 10L;
    private static final long TARGET_MEMBER_ID = 99L;
    private static final String REQUESTER_EMAIL = "owner@example.com";

    @Mock
    private FamilyRepository familyRepository;
    @Mock
    private FamilyMemberRepository familyMemberRepository;
    @Mock
    private FamilyInvitationRepository familyInvitationRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private FamilyMapper familyMapper;
    @Mock
    private HealthProfileRepository healthProfileRepository;
    @Mock
    private ProfilePrivacyGrantRepository profilePrivacyGrantRepository;
    @Mock
    private FamilyLifecycleAuditLogRepository familyLifecycleAuditLogRepository;
    @Mock
    private NotificationService notificationService;

    @InjectMocks
    private FamilyServiceImpl familyService;

    private User requester;
    private User targetUser;
    private Family family;

    @BeforeEach
    void setUp() {
        requester = user(1L, REQUESTER_EMAIL);
        targetUser = user(2L, "member@example.com");
        family = Family.builder()
                .name("Nguyen family")
                .owner(requester)
                .build();
        family.setId(FAMILY_ID);

        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(REQUESTER_EMAIL, "n/a", List.of()));
        lenient().when(userRepository.findByEmail(REQUESTER_EMAIL)).thenReturn(Optional.of(requester));
        lenient().when(familyRepository.findByIdForUpdate(FAMILY_ID)).thenReturn(Optional.of(family));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        FamilyRequestContext.clear();
    }

    @Test
    void getFamilyById_rejectsNonPositiveIdBeforePrincipalOrFamilyLookup() {
        assertThrows(BadRequestException.class, () -> familyService.getFamilyById(0L));

        verify(userRepository, never()).findByEmail(anyString());
        verify(familyMemberRepository, never()).findAllByFamilyIdWithUser(any());
        verify(familyRepository, never()).findById(any());
    }

    @Test
    void familyMutations_rejectNonPositiveFamilyIdBeforePrincipalOrFamilyLookup() {
        assertThrows(BadRequestException.class, () -> familyService.leaveFamily(-1L));
        assertThrows(BadRequestException.class, () -> familyService.inviteMember(0L, new InviteMemberRequest()));
        assertThrows(BadRequestException.class, () -> familyService.removeMember(0L, TARGET_MEMBER_ID));

        verify(userRepository, never()).findByEmail(anyString());
        verify(familyRepository, never()).findByIdForUpdate(any());
    }

    @Test
    void familyMutationPayloads_rejectNullBeforeAuthenticationOrLookup() {
        assertThrows(BadRequestException.class, () -> familyService.createFamily(null));
        assertThrows(BadRequestException.class, () -> familyService.inviteMember(FAMILY_ID, null));
        assertThrows(BadRequestException.class, () -> familyService.handleInvitation(501L, null));
        assertThrows(BadRequestException.class, () -> familyService.joinByCode((JoinFamilyByCodeRequest) null));
        assertThrows(BadRequestException.class, () -> familyService.updateMemberRole(FAMILY_ID, TARGET_MEMBER_ID, null));
        assertThrows(BadRequestException.class, () -> familyService.transferOwnership(FAMILY_ID, null));

        verifyNoInteractions(
                familyRepository,
                familyMemberRepository,
                familyInvitationRepository,
                userRepository,
                familyMapper,
                healthProfileRepository,
                profilePrivacyGrantRepository,
                familyLifecycleAuditLogRepository,
                notificationService
        );
    }

    @Test
    void familyMutationIdentifiers_rejectNonPositiveBeforeAuthenticationOrLookup() {
        assertThrows(BadRequestException.class, () -> familyService.handleInvitation(0L, new UpdateInvitationRequest()));
        assertThrows(BadRequestException.class, () -> familyService.cancelInvitation(FAMILY_ID, 0L));
        assertThrows(BadRequestException.class, () -> familyService.updateMemberRole(FAMILY_ID, 0L, new UpdateRoleRequest()));
        assertThrows(BadRequestException.class, () -> familyService.removeMember(FAMILY_ID, 0L));

        TransferOwnershipRequest transferRequest = new TransferOwnershipRequest();
        assertThrows(BadRequestException.class, () -> familyService.transferOwnership(FAMILY_ID, transferRequest));

        verifyNoInteractions(
                familyRepository,
                familyMemberRepository,
                familyInvitationRepository,
                userRepository,
                familyMapper,
                healthProfileRepository,
                profilePrivacyGrantRepository,
                familyLifecycleAuditLogRepository,
                notificationService
        );
    }

    @Test
    void updateMemberRole_rejectsMemberRequesterBeforeMutation() {
        FamilyMember requesterMember = member(1L, requester, FamilyRole.MEMBER);
        when(familyMemberRepository.findByFamilyIdAndUserId(FAMILY_ID, requester.getId()))
                .thenReturn(Optional.of(requesterMember));

        UpdateRoleRequest request = UpdateRoleRequest.builder()
                .role(FamilyRole.ADMIN)
                .build();

        assertThrows(
                AccessDeniedException.class,
                () -> familyService.updateMemberRole(FAMILY_ID, TARGET_MEMBER_ID, request));

        verify(familyMemberRepository, never()).findById(any());
        verify(familyMemberRepository, never()).save(any());
    }

    @Test
    void updateMemberRole_rejectsAssigningOwnerRole() {
        FamilyMember requesterMember = member(1L, requester, FamilyRole.OWNER);
        FamilyMember targetMember = member(TARGET_MEMBER_ID, targetUser, FamilyRole.MEMBER);
        when(familyMemberRepository.findByFamilyIdAndUserId(FAMILY_ID, requester.getId()))
                .thenReturn(Optional.of(requesterMember));
        when(familyMemberRepository.findById(TARGET_MEMBER_ID)).thenReturn(Optional.of(targetMember));

        UpdateRoleRequest request = UpdateRoleRequest.builder()
                .role(FamilyRole.OWNER)
                .build();

        assertThrows(
                BadRequestException.class,
                () -> familyService.updateMemberRole(FAMILY_ID, TARGET_MEMBER_ID, request));

        verify(familyMemberRepository, never()).save(any());
    }

    @Test
    void updateMemberRole_rejectsAdminDemotingAnotherAdmin() {
        FamilyMember requesterMember = member(1L, requester, FamilyRole.ADMIN);
        FamilyMember targetMember = member(TARGET_MEMBER_ID, targetUser, FamilyRole.ADMIN);
        when(familyMemberRepository.findByFamilyIdAndUserId(FAMILY_ID, requester.getId()))
                .thenReturn(Optional.of(requesterMember));
        when(familyMemberRepository.findById(TARGET_MEMBER_ID)).thenReturn(Optional.of(targetMember));

        UpdateRoleRequest request = UpdateRoleRequest.builder()
                .role(FamilyRole.MEMBER)
                .build();

        assertThrows(
                AccessDeniedException.class,
                () -> familyService.updateMemberRole(FAMILY_ID, TARGET_MEMBER_ID, request));

        verify(familyMemberRepository, never()).save(any());
        verify(familyLifecycleAuditLogRepository, never()).save(any());
    }

    @Test
    void updateMemberRole_rejectsChangingExistingOwnerRole() {
        FamilyMember requesterMember = member(1L, requester, FamilyRole.OWNER);
        FamilyMember targetMember = member(TARGET_MEMBER_ID, targetUser, FamilyRole.OWNER);
        when(familyMemberRepository.findByFamilyIdAndUserId(FAMILY_ID, requester.getId()))
                .thenReturn(Optional.of(requesterMember));
        when(familyMemberRepository.findById(TARGET_MEMBER_ID)).thenReturn(Optional.of(targetMember));

        UpdateRoleRequest request = UpdateRoleRequest.builder()
                .role(FamilyRole.ADMIN)
                .build();

        assertThrows(
                BadRequestException.class,
                () -> familyService.updateMemberRole(FAMILY_ID, TARGET_MEMBER_ID, request));

        verify(familyMemberRepository, never()).save(any());
    }

    @Test
    void getJoinCode_requiresExplicitActiveFamilyWhenUserBelongsToMultipleFamilies() {
        FamilyMember firstMembership = member(1L, requester, FamilyRole.OWNER);
        Family secondFamily = Family.builder().name("Pham family").owner(requester).build();
        secondFamily.setId(11L);
        FamilyMember secondMembership = FamilyMember.builder()
                .family(secondFamily)
                .user(requester)
                .role(FamilyRole.ADMIN)
                .build();
        secondMembership.setId(2L);

        when(familyMemberRepository.findAllByUserId(requester.getId()))
                .thenReturn(java.util.List.of(firstMembership, secondMembership));

        BadRequestException exception = assertThrows(BadRequestException.class, () -> familyService.getJoinCode());
        assertEquals("Vui lòng chọn gia đình đang hoạt động trước khi thực hiện thao tác này", exception.getMessage());
    }

    @Test
    void getReceivedInvitationsPage_preservesRecipientScopeAndPageMetadata() {
        FamilyInvitation invitation = invitation(501L, targetUser, InvitationStatus.PENDING);
        when(familyInvitationRepository.findReceivedInvitationsPage(
                eq(requester.getId()),
                eq(requester.getEmail()),
                eq(InvitationStatus.PENDING),
                any(Instant.class),
                any(PageRequest.class)))
                .thenReturn(new PageImpl<>(List.of(invitation), PageRequest.of(0, 1), 3));

        var response = familyService.getReceivedInvitationsPage(PageRequest.of(0, 1));

        assertEquals(1, response.getContent().size());
        assertEquals(3, response.getTotalElements());
        assertEquals(3, response.getTotalPages());
        verify(familyInvitationRepository).findReceivedInvitationsPage(
                eq(requester.getId()),
                eq(requester.getEmail()),
                eq(InvitationStatus.PENDING),
                any(Instant.class),
                any(PageRequest.class));
    }

    @Test
    void getJoinCode_rejectsUserNotBelongingToActiveFamily() {
        FamilyRequestContext.set(FAMILY_ID, FamilyRole.OWNER);
        when(familyMemberRepository.findByFamilyIdAndUserId(FAMILY_ID, requester.getId()))
                .thenReturn(Optional.empty());

        AccessDeniedException exception = assertThrows(
                AccessDeniedException.class,
                () -> familyService.getJoinCode());
        assertEquals("Bạn không thuộc gia đình này", exception.getMessage());
    }

    @Test
    void rotateJoinCodeLocksFamilyAndAllocatorBeforePersisting() {
        FamilyMember ownerMembership = member(1L, requester, FamilyRole.OWNER);
        FamilyRequestContext.set(FAMILY_ID, FamilyRole.OWNER);
        when(familyMemberRepository.findByFamilyIdAndUserId(FAMILY_ID, requester.getId()))
                .thenReturn(Optional.of(ownerMembership));
        when(familyRepository.existsByJoinCode(anyString())).thenReturn(false);
        when(familyRepository.save(family)).thenReturn(family);

        familyService.rotateJoinCode();

        InOrder order = inOrder(familyRepository);
        order.verify(familyRepository).findByIdForUpdate(FAMILY_ID);
        order.verify(familyRepository).acquireJoinCodeAllocationLock(any(Long.class));
        order.verify(familyRepository).existsByJoinCode(anyString());
        order.verify(familyRepository).save(family);
    }

    @Test
    void rotateJoinCodeRetriesCollisionWhileHoldingAllocatorLock() {
        FamilyMember ownerMembership = member(1L, requester, FamilyRole.OWNER);
        FamilyRequestContext.set(FAMILY_ID, FamilyRole.OWNER);
        when(familyMemberRepository.findByFamilyIdAndUserId(FAMILY_ID, requester.getId()))
                .thenReturn(Optional.of(ownerMembership));
        when(familyRepository.existsByJoinCode(anyString())).thenReturn(true, false);
        when(familyRepository.save(family)).thenReturn(family);

        familyService.rotateJoinCode();

        verify(familyRepository).acquireJoinCodeAllocationLock(any(Long.class));
        verify(familyRepository, times(2)).existsByJoinCode(anyString());
        verify(familyRepository).save(family);
    }

    @Test
    void rotateJoinCodeStopsAfterBoundedCollisionAttempts() {
        FamilyMember ownerMembership = member(1L, requester, FamilyRole.OWNER);
        FamilyRequestContext.set(FAMILY_ID, FamilyRole.OWNER);
        when(familyMemberRepository.findByFamilyIdAndUserId(FAMILY_ID, requester.getId()))
                .thenReturn(Optional.of(ownerMembership));
        when(familyRepository.existsByJoinCode(anyString())).thenReturn(true);

        assertThrows(IllegalStateException.class, () -> familyService.rotateJoinCode());

        verify(familyRepository).acquireJoinCodeAllocationLock(any(Long.class));
        verify(familyRepository, times(32)).existsByJoinCode(anyString());
        verify(familyRepository, never()).save(any());
    }

    @Test
    void getJoinCodeRechecksManagerRoleAfterFamilyLock() {
        FamilyMember ownerBeforeLock = member(1L, requester, FamilyRole.OWNER);
        FamilyMember memberAfterLock = member(1L, requester, FamilyRole.MEMBER);
        FamilyRequestContext.set(FAMILY_ID, FamilyRole.OWNER);
        when(familyMemberRepository.findByFamilyIdAndUserId(FAMILY_ID, requester.getId()))
                .thenReturn(Optional.of(ownerBeforeLock), Optional.of(memberAfterLock));

        assertThrows(AccessDeniedException.class, () -> familyService.getJoinCode());

        verify(familyRepository).findByIdForUpdate(FAMILY_ID);
        verify(familyRepository, never()).acquireJoinCodeAllocationLock(any(Long.class));
        verify(familyRepository, never()).save(any());
    }

    @Test
    void rotateJoinCodeRechecksManagerRoleAfterFamilyLock() {
        FamilyMember ownerBeforeLock = member(1L, requester, FamilyRole.OWNER);
        FamilyMember memberAfterLock = member(1L, requester, FamilyRole.MEMBER);
        FamilyRequestContext.set(FAMILY_ID, FamilyRole.OWNER);
        when(familyMemberRepository.findByFamilyIdAndUserId(FAMILY_ID, requester.getId()))
                .thenReturn(Optional.of(ownerBeforeLock), Optional.of(memberAfterLock));

        assertThrows(AccessDeniedException.class, () -> familyService.rotateJoinCode());

        verify(familyRepository).findByIdForUpdate(FAMILY_ID);
        verify(familyRepository, never()).acquireJoinCodeAllocationLock(any(Long.class));
        verify(familyRepository, never()).save(any());
    }

    @Test
    void getMyFamily_performsOneUserLookupAndDoesNotCallPublicGetFamilyById() {
        FamilyRequestContext.set(FAMILY_ID, FamilyRole.OWNER);
        FamilyMember requesterMember = member(1L, requester, FamilyRole.OWNER);

        when(familyRepository.findById(FAMILY_ID)).thenReturn(Optional.of(family));
        when(familyMemberRepository.findAllByFamilyIdWithUser(FAMILY_ID)).thenReturn(List.of(requesterMember));
        when(familyMapper.toFamilyDetailResponse(family)).thenReturn(new FamilyDetailResponse());
        FamilyMemberResponse memberResponse = new FamilyMemberResponse();
        memberResponse.setFullName(requester.getFullName());
        when(familyMapper.toFamilyMemberResponse(requesterMember)).thenReturn(memberResponse);

        FamilyDetailResponse response = familyService.getMyFamily();

        assertNotNull(response);
        verify(userRepository, times(1)).findByEmail(REQUESTER_EMAIL);
        verify(familyMemberRepository, times(1)).findAllByFamilyIdWithUser(FAMILY_ID);
        verify(familyMemberRepository, never()).findByFamilyIdAndUserId(any(), any());
        verify(familyMemberRepository, never()).existsByFamilyIdAndUserId(any(), any());
    }

    @Test
    void getFamilyById_deniesNonMemberAndDoesNotBuildResponseOrQueryExists() {
        FamilyMember otherMember = member(2L, targetUser, FamilyRole.OWNER);
        when(familyMemberRepository.findAllByFamilyIdWithUser(FAMILY_ID)).thenReturn(List.of(otherMember));

        AccessDeniedException exception = assertThrows(
                AccessDeniedException.class,
                () -> familyService.getFamilyById(FAMILY_ID));

        assertEquals("Bạn không thuộc gia đình này", exception.getMessage());
        verify(familyRepository, never()).findById(any());
        verify(familyMemberRepository, never()).existsByFamilyIdAndUserId(any(), any());
        verify(healthProfileRepository, never()).findReadableMemberProfiles(any(), any());
        verify(familyMapper, never()).toFamilyDetailResponse(any());
    }

    @Test
    void getMyFamily_requiresExplicitActiveFamilyContext() {
        assertThrows(BadRequestException.class, () -> familyService.getMyFamily());

        verify(familyMemberRepository, never()).findAllByUserId(any());
        verify(familyMemberRepository, never()).findByFamilyIdAndUserId(any(), any());
    }

    @Test
    void joinByCode_rejectsBlankJoinCodeBeforeRepositoryLookup() {
        BadRequestException exception = assertThrows(BadRequestException.class, () -> familyService.joinByCode(
                com.medicare.backend.features.family.dto.request.JoinFamilyByCodeRequest.builder()
                        .joinCode("   ")
                        .build()
        ));
        assertEquals("Mã gia đình không được để trống", exception.getMessage());

        verify(familyRepository, never()).findByJoinCode(anyString());
    }

    @Test
    void joinByCode_rejectsMalformedJoinCodeBeforeAuthenticationOrRepositoryLookup() {
        BadRequestException exception = assertThrows(BadRequestException.class, () -> familyService.joinByCode(
                com.medicare.backend.features.family.dto.request.JoinFamilyByCodeRequest.builder()
                        .joinCode("O0-invalid")
                        .build()
        ));
        assertEquals("Mã gia đình không hợp lệ", exception.getMessage());

        verifyNoInteractions(userRepository, familyRepository);
    }

    @Test
    void joinByCode_translatesConcurrentMembershipRaceToConflict() {
        when(familyRepository.findByJoinCodeForUpdate("J2NCDE"))
                .thenReturn(Optional.of(family));
        when(familyMemberRepository.existsByFamilyIdAndUserId(FAMILY_ID, requester.getId()))
                .thenReturn(false);
        org.mockito.Mockito.doThrow(new DataIntegrityViolationException("duplicate membership"))
                .when(familyMemberRepository).saveAndFlush(any(FamilyMember.class));

        assertThrows(DuplicateResourceException.class, () -> familyService.joinByCode(
                com.medicare.backend.features.family.dto.request.JoinFamilyByCodeRequest.builder()
                        .joinCode("j2n cde")
                        .role(FamilyRole.MEMBER)
                        .build()
        ));
        verify(familyRepository).findByJoinCodeForUpdate("J2NCDE");
        verify(familyRepository, never()).findByJoinCode("J2NCDE");
    }

    @Test
    void leaveFamily_rejectsOwnerBeforeRevokingAccess() {
        FamilyMember ownerMembership = member(1L, requester, FamilyRole.OWNER);
        when(familyRepository.findByIdForUpdate(FAMILY_ID)).thenReturn(Optional.of(family));
        when(familyMemberRepository.findByFamilyIdAndUserId(FAMILY_ID, requester.getId()))
                .thenReturn(Optional.of(ownerMembership));

        assertThrows(BadRequestException.class, () -> familyService.leaveFamily(FAMILY_ID));

        verify(profilePrivacyGrantRepository, never()).revokePersonalProfileGrants(any(), any(), any());
        verify(familyMemberRepository, never()).delete(any());
        verify(familyLifecycleAuditLogRepository, never()).save(any());
    }

    @Test
    void leaveFamily_revokesOnlyCurrentFamilyVisibilityAndAudits() {
        family.setOwner(user(3L, "actual-owner@example.com"));
        FamilyMember membership = member(1L, requester, FamilyRole.MEMBER);
        when(familyRepository.findByIdForUpdate(FAMILY_ID)).thenReturn(Optional.of(family));
        when(familyMemberRepository.findByFamilyIdAndUserId(FAMILY_ID, requester.getId()))
                .thenReturn(Optional.of(membership));

        familyService.leaveFamily(FAMILY_ID);

        verify(profilePrivacyGrantRepository)
                .revokePersonalProfileGrants(eq(FAMILY_ID), eq(requester.getId()), any());
        verify(familyMemberRepository).delete(membership);
        FamilyLifecycleAuditLog audit = captureAudit();
        assertEquals(FamilyLifecycleAction.MEMBER_LEFT, audit.getAction());
        assertEquals(FAMILY_ID, audit.getFamily().getId());
        assertEquals(requester.getId(), audit.getTargetUser().getId());
        assertEquals(FamilyRole.MEMBER, audit.getPreviousRole());
    }

    @Test
    void removeMember_rejectsMemberRequesterBeforeLoadingTarget() {
        family.setOwner(user(3L, "actual-owner@example.com"));
        FamilyMember requesterMembership = member(1L, requester, FamilyRole.MEMBER);
        when(familyRepository.findByIdForUpdate(FAMILY_ID)).thenReturn(Optional.of(family));
        when(familyMemberRepository.findByFamilyIdAndUserId(FAMILY_ID, requester.getId()))
                .thenReturn(Optional.of(requesterMembership));

        assertThrows(
                AccessDeniedException.class,
                () -> familyService.removeMember(FAMILY_ID, TARGET_MEMBER_ID));

        verify(familyMemberRepository, never()).findById(any());
        verify(profilePrivacyGrantRepository, never()).revokePersonalProfileGrants(any(), any(), any());
    }

    @Test
    void removeMember_rejectsAdminRemovingAnotherAdmin() {
        family.setOwner(user(3L, "actual-owner@example.com"));
        FamilyMember requesterMembership = member(1L, requester, FamilyRole.ADMIN);
        FamilyMember targetMembership = member(TARGET_MEMBER_ID, targetUser, FamilyRole.ADMIN);
        when(familyRepository.findByIdForUpdate(FAMILY_ID)).thenReturn(Optional.of(family));
        when(familyMemberRepository.findByFamilyIdAndUserId(FAMILY_ID, requester.getId()))
                .thenReturn(Optional.of(requesterMembership));
        when(familyMemberRepository.findById(TARGET_MEMBER_ID)).thenReturn(Optional.of(targetMembership));

        assertThrows(
                AccessDeniedException.class,
                () -> familyService.removeMember(FAMILY_ID, TARGET_MEMBER_ID));

        verify(familyMemberRepository, never()).delete(any());
        verify(familyLifecycleAuditLogRepository, never()).save(any());
    }

    @Test
    void removeMember_ownerRevokesFamilyVisibilityDeletesAndAudits() {
        FamilyMember requesterMembership = member(1L, requester, FamilyRole.OWNER);
        FamilyMember targetMembership = member(TARGET_MEMBER_ID, targetUser, FamilyRole.MEMBER);
        when(familyRepository.findByIdForUpdate(FAMILY_ID)).thenReturn(Optional.of(family));
        when(familyMemberRepository.findByFamilyIdAndUserId(FAMILY_ID, requester.getId()))
                .thenReturn(Optional.of(requesterMembership));
        when(familyMemberRepository.findById(TARGET_MEMBER_ID)).thenReturn(Optional.of(targetMembership));

        familyService.removeMember(FAMILY_ID, TARGET_MEMBER_ID);

        verify(profilePrivacyGrantRepository)
                .revokePersonalProfileGrants(eq(FAMILY_ID), eq(targetUser.getId()), any());
        verify(familyMemberRepository).delete(targetMembership);
        FamilyLifecycleAuditLog audit = captureAudit();
        assertEquals(FamilyLifecycleAction.MEMBER_REMOVED, audit.getAction());
        assertEquals(targetUser.getId(), audit.getTargetUser().getId());
        assertEquals(FamilyRole.MEMBER, audit.getPreviousRole());
    }

    @Test
    void transferOwnership_updatesBothRolesAndFamilyOwner() {
        FamilyMember currentOwner = member(1L, requester, FamilyRole.OWNER);
        FamilyMember nextOwner = member(TARGET_MEMBER_ID, targetUser, FamilyRole.ADMIN);
        TransferOwnershipRequest request = new TransferOwnershipRequest();
        request.setTargetMemberId(TARGET_MEMBER_ID);
        when(familyRepository.findByIdForUpdate(FAMILY_ID)).thenReturn(Optional.of(family));
        when(familyMemberRepository.findByFamilyIdAndUserId(FAMILY_ID, requester.getId()))
                .thenReturn(Optional.of(currentOwner));
        when(familyMemberRepository.findById(TARGET_MEMBER_ID)).thenReturn(Optional.of(nextOwner));

        familyService.transferOwnership(FAMILY_ID, request);

        assertEquals(FamilyRole.ADMIN, currentOwner.getRole());
        assertEquals(FamilyRole.OWNER, nextOwner.getRole());
        assertEquals(targetUser.getId(), family.getOwner().getId());
        verify(familyMemberRepository).save(currentOwner);
        verify(familyMemberRepository).save(nextOwner);
        verify(familyRepository).save(family);
        FamilyLifecycleAuditLog audit = captureAudit();
        assertEquals(FamilyLifecycleAction.OWNERSHIP_TRANSFERRED, audit.getAction());
        assertEquals(FamilyRole.ADMIN, audit.getPreviousRole());
        assertEquals(FamilyRole.OWNER, audit.getNewRole());
    }

    @Test
    void transferOwnership_notifiesOnlyTheNewOwner() {
        FamilyMember currentOwner = member(1L, requester, FamilyRole.OWNER);
        FamilyMember nextOwner = member(TARGET_MEMBER_ID, targetUser, FamilyRole.MEMBER);
        TransferOwnershipRequest request = new TransferOwnershipRequest();
        request.setTargetMemberId(TARGET_MEMBER_ID);
        when(familyRepository.findByIdForUpdate(FAMILY_ID)).thenReturn(Optional.of(family));
        when(familyMemberRepository.findByFamilyIdAndUserId(FAMILY_ID, requester.getId()))
                .thenReturn(Optional.of(currentOwner));
        when(familyMemberRepository.findById(TARGET_MEMBER_ID)).thenReturn(Optional.of(nextOwner));

        familyService.transferOwnership(FAMILY_ID, request);

        ArgumentCaptor<String> title = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(notificationService, times(1)).createNotificationForUser(
                eq(targetUser),
                title.capture(),
                body.capture(),
                eq(com.medicare.backend.features.notification.enums.NotificationType.FAMILY),
                eq("FAMILY"),
                eq(FAMILY_ID));
        verify(notificationService, never()).createNotificationForUser(
                eq(requester), anyString(), anyString(), any(), anyString(), any());
        assertEquals("Bạn đã trở thành chủ hộ", title.getValue());
        assertEquals("Test User đã chuyển quyền chủ hộ gia đình Nguyen family cho bạn.", body.getValue());
    }

    @Test
    void removeMember_notifiesTheRemovedMemberWithoutFamilyDetails() {
        FamilyMember requesterMembership = member(1L, requester, FamilyRole.OWNER);
        FamilyMember targetMembership = member(TARGET_MEMBER_ID, targetUser, FamilyRole.MEMBER);
        when(familyRepository.findByIdForUpdate(FAMILY_ID)).thenReturn(Optional.of(family));
        when(familyMemberRepository.findByFamilyIdAndUserId(FAMILY_ID, requester.getId()))
                .thenReturn(Optional.of(requesterMembership));
        when(familyMemberRepository.findById(TARGET_MEMBER_ID)).thenReturn(Optional.of(targetMembership));

        familyService.removeMember(FAMILY_ID, TARGET_MEMBER_ID);

        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(notificationService, times(1)).createNotificationForUser(
                eq(targetUser),
                eq("Bạn đã được đưa ra khỏi gia đình"),
                body.capture(),
                eq(com.medicare.backend.features.notification.enums.NotificationType.FAMILY),
                eq("FAMILY"),
                eq(FAMILY_ID));
        verify(notificationService, never()).createNotificationForUser(
                eq(requester), anyString(), anyString(), any(), anyString(), any());
        assertEquals(
                "Test User đã xóa bạn khỏi gia đình Nguyen family. Bạn không còn xem được hồ sơ trong gia đình này.",
                body.getValue());
    }

    @Test
    void removeMember_rejectedRequestSendsNoNotification() {
        family.setOwner(user(3L, "actual-owner@example.com"));
        FamilyMember requesterMembership = member(1L, requester, FamilyRole.ADMIN);
        FamilyMember targetMembership = member(TARGET_MEMBER_ID, targetUser, FamilyRole.ADMIN);
        when(familyRepository.findByIdForUpdate(FAMILY_ID)).thenReturn(Optional.of(family));
        when(familyMemberRepository.findByFamilyIdAndUserId(FAMILY_ID, requester.getId()))
                .thenReturn(Optional.of(requesterMembership));
        when(familyMemberRepository.findById(TARGET_MEMBER_ID)).thenReturn(Optional.of(targetMembership));

        assertThrows(
                AccessDeniedException.class,
                () -> familyService.removeMember(FAMILY_ID, TARGET_MEMBER_ID));

        verifyNoInteractions(notificationService);
    }

    @Test
    void transferOwnership_rejectsNonOwner() {
        family.setOwner(user(3L, "actual-owner@example.com"));
        FamilyMember requesterMembership = member(1L, requester, FamilyRole.ADMIN);
        TransferOwnershipRequest request = new TransferOwnershipRequest();
        request.setTargetMemberId(TARGET_MEMBER_ID);
        when(familyRepository.findByIdForUpdate(FAMILY_ID)).thenReturn(Optional.of(family));
        when(familyMemberRepository.findByFamilyIdAndUserId(FAMILY_ID, requester.getId()))
                .thenReturn(Optional.of(requesterMembership));

        assertThrows(
                AccessDeniedException.class,
                () -> familyService.transferOwnership(FAMILY_ID, request));

        verify(familyMemberRepository, never()).findById(any());
        verify(familyRepository, never()).save(any());
    }

    @Test
    void cancelInvitation_senderCanCancelPendingInvitation() {
        FamilyMember requesterMembership = member(1L, requester, FamilyRole.MEMBER);
        FamilyInvitation invitation = invitation(501L, requester, InvitationStatus.PENDING);
        when(familyRepository.findByIdForUpdate(FAMILY_ID)).thenReturn(Optional.of(family));
        when(familyInvitationRepository.findByIdForUpdate(invitation.getId()))
                .thenReturn(Optional.of(invitation));
        when(familyMemberRepository.findByFamilyIdAndUserId(FAMILY_ID, requester.getId()))
                .thenReturn(Optional.of(requesterMembership));

        familyService.cancelInvitation(FAMILY_ID, invitation.getId());

        assertEquals(InvitationStatus.CANCELLED, invitation.getStatus());
        verify(familyInvitationRepository).save(invitation);
        FamilyLifecycleAuditLog audit = captureAudit();
        assertEquals(FamilyLifecycleAction.INVITATION_CANCELLED, audit.getAction());
        assertEquals(invitation.getId(), audit.getInvitationId());
    }

    @Test
    void cancelInvitation_rejectsAlreadyHandledInvitation() {
        FamilyMember requesterMembership = member(1L, requester, FamilyRole.OWNER);
        FamilyInvitation invitation = invitation(501L, requester, InvitationStatus.ACCEPTED);
        when(familyRepository.findByIdForUpdate(FAMILY_ID)).thenReturn(Optional.of(family));
        when(familyInvitationRepository.findByIdForUpdate(invitation.getId()))
                .thenReturn(Optional.of(invitation));
        when(familyMemberRepository.findByFamilyIdAndUserId(FAMILY_ID, requester.getId()))
                .thenReturn(Optional.of(requesterMembership));

        assertThrows(
                BadRequestException.class,
                () -> familyService.cancelInvitation(FAMILY_ID, invitation.getId()));

        verify(familyInvitationRepository, never()).save(any());
        verify(familyLifecycleAuditLogRepository, never()).save(any());
    }

    @Test
    void handleInvitation_rejectsExpiredPendingInvitation() {
        FamilyInvitation invitation = invitation(501L, targetUser, InvitationStatus.PENDING);
        invitation.setRecipient(requester);
        invitation.setExpiresAt(Instant.now().minusSeconds(1));
        UpdateInvitationRequest request = UpdateInvitationRequest.builder()
                .status(InvitationStatus.ACCEPTED)
                .build();
        when(familyInvitationRepository.findById(invitation.getId())).thenReturn(Optional.of(invitation));
        when(familyRepository.findByIdForUpdate(FAMILY_ID)).thenReturn(Optional.of(family));
        when(familyInvitationRepository.findByIdForUpdate(invitation.getId())).thenReturn(Optional.of(invitation));

        assertThrows(
                BadRequestException.class,
                () -> familyService.handleInvitation(invitation.getId(), request));

        assertEquals(InvitationStatus.EXPIRED, invitation.getStatus());
        verify(familyInvitationRepository).save(invitation);
        FamilyLifecycleAuditLog audit = captureAudit();
        assertEquals(FamilyLifecycleAction.INVITATION_EXPIRED, audit.getAction());
        verify(familyMemberRepository, never()).saveAndFlush(any());
    }

    @Test
    void handleInvitation_rejectsCancelledAsRecipientAction() {
        FamilyInvitation invitation = invitation(501L, targetUser, InvitationStatus.PENDING);
        invitation.setRecipient(requester);
        UpdateInvitationRequest request = UpdateInvitationRequest.builder()
                .status(InvitationStatus.CANCELLED)
                .build();
        when(familyInvitationRepository.findById(invitation.getId())).thenReturn(Optional.of(invitation));
        when(familyRepository.findByIdForUpdate(FAMILY_ID)).thenReturn(Optional.of(family));
        when(familyInvitationRepository.findByIdForUpdate(invitation.getId())).thenReturn(Optional.of(invitation));

        assertThrows(
                BadRequestException.class,
                () -> familyService.handleInvitation(invitation.getId(), request));

        verify(familyInvitationRepository, never()).save(any());
    }

    @Test
    void handleInvitation_acceptsExistingMemberWithoutDuplicateMembership() {
        FamilyInvitation invitation = invitation(501L, targetUser, InvitationStatus.PENDING);
        invitation.setRecipient(requester);
        UpdateInvitationRequest request = UpdateInvitationRequest.builder()
                .status(InvitationStatus.ACCEPTED)
                .build();
        when(familyInvitationRepository.findById(invitation.getId())).thenReturn(Optional.of(invitation));
        when(familyInvitationRepository.findByIdForUpdate(invitation.getId())).thenReturn(Optional.of(invitation));
        when(familyMemberRepository.existsByFamilyIdAndUserId(FAMILY_ID, requester.getId())).thenReturn(true);
        when(familyInvitationRepository.save(invitation)).thenReturn(invitation);

        familyService.handleInvitation(invitation.getId(), request);

        assertEquals(InvitationStatus.ACCEPTED, invitation.getStatus());
        verify(familyMemberRepository, never()).saveAndFlush(any());
        verify(familyInvitationRepository).save(invitation);
        FamilyLifecycleAuditLog audit = captureAudit();
        assertEquals(FamilyLifecycleAction.INVITATION_ACCEPTED, audit.getAction());
    }

    @Test
    void inviteMember_serializesDuplicateChecksBehindFamilyLock() {
        FamilyMember ownerMembership = member(1L, requester, FamilyRole.OWNER);
        when(familyMemberRepository.findByFamilyIdAndUserId(FAMILY_ID, requester.getId()))
                .thenReturn(Optional.of(ownerMembership));
        when(userRepository.findByEmail(targetUser.getEmail())).thenReturn(Optional.of(targetUser));
        when(familyMemberRepository.existsByFamilyIdAndUserId(FAMILY_ID, targetUser.getId()))
                .thenReturn(false);
        when(familyInvitationRepository.existsByFamily_IdAndRecipientEmailIgnoreCaseAndStatusAndExpiresAtAfter(
                eq(FAMILY_ID), eq(targetUser.getEmail()), eq(InvitationStatus.PENDING), any(Instant.class)))
                .thenReturn(false);
        when(familyInvitationRepository.save(any(FamilyInvitation.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        familyService.inviteMember(FAMILY_ID, InviteMemberRequest.builder()
                .email(targetUser.getEmail())
                .role(FamilyRole.MEMBER)
                .build());

        InOrder order = inOrder(userRepository, familyRepository, familyMemberRepository, familyInvitationRepository);
        order.verify(userRepository).findByEmail(REQUESTER_EMAIL);
        order.verify(familyRepository).findByIdForUpdate(FAMILY_ID);
        order.verify(familyMemberRepository).findByFamilyIdAndUserId(FAMILY_ID, requester.getId());
        order.verify(userRepository).findByEmail(targetUser.getEmail());
        order.verify(familyMemberRepository).existsByFamilyIdAndUserId(FAMILY_ID, targetUser.getId());
        order.verify(familyInvitationRepository).existsByFamily_IdAndRecipientEmailIgnoreCaseAndStatusAndExpiresAtAfter(
                eq(FAMILY_ID), eq(targetUser.getEmail()), eq(InvitationStatus.PENDING), any(Instant.class));
        order.verify(familyInvitationRepository).save(any(FamilyInvitation.class));
    }
    @Test
    void getMyFamilies_batchesMemberCounts() {
        Family secondFamily = Family.builder()
                .name("Second family")
                .owner(requester)
                .build();
        secondFamily.setId(11L);
        FamilyMember firstMembership = member(1L, requester, FamilyRole.OWNER);
        FamilyMember secondMembership = FamilyMember.builder()
                .family(secondFamily)
                .user(requester)
                .role(FamilyRole.ADMIN)
                .build();
        secondMembership.setId(2L);

        FamilyMemberCountProjection firstCount = org.mockito.Mockito.mock(FamilyMemberCountProjection.class);
        FamilyMemberCountProjection secondCount = org.mockito.Mockito.mock(FamilyMemberCountProjection.class);
        when(firstCount.getFamilyId()).thenReturn(FAMILY_ID);
        when(firstCount.getCount()).thenReturn(3L);
        when(secondCount.getFamilyId()).thenReturn(11L);
        when(secondCount.getCount()).thenReturn(5L);
        when(familyMemberRepository.findAllByUserIdWithFamily(requester.getId()))
                .thenReturn(List.of(firstMembership, secondMembership));
        when(familyMemberRepository.countByFamilyIdIn(List.of(FAMILY_ID, 11L)))
                .thenReturn(List.of(firstCount, secondCount));

        var response = familyService.getMyFamilies();

        assertEquals(2, response.size());
        assertEquals(3, response.get(0).getMemberCount());
        assertEquals(5, response.get(1).getMemberCount());
        verify(familyMemberRepository, never()).findAllByFamilyId(any());
    }

    @Test
    void getMyFamiliesPage_batchesMemberCountsAndPreservesPageMetadata() {
        FamilyMember membership = member(1L, requester, FamilyRole.OWNER);
        FamilyMemberCountProjection count = org.mockito.Mockito.mock(FamilyMemberCountProjection.class);
        when(count.getFamilyId()).thenReturn(FAMILY_ID);
        when(count.getCount()).thenReturn(4L);
        when(familyMemberRepository.findPageByUserIdWithFamily(eq(requester.getId()), any(PageRequest.class)))
                .thenReturn(new PageImpl<>(List.of(membership), PageRequest.of(0, 1), 3));
        when(familyMemberRepository.countByFamilyIdIn(List.of(FAMILY_ID)))
                .thenReturn(List.of(count));

        var response = familyService.getMyFamiliesPage(PageRequest.of(0, 1));

        assertEquals(1, response.getContent().size());
        assertEquals(4, response.getContent().get(0).getMemberCount());
        assertEquals(3, response.getTotalElements());
        assertEquals(3, response.getTotalPages());
        verify(familyMemberRepository).findPageByUserIdWithFamily(
                eq(requester.getId()), any(PageRequest.class));
    }

    @Test
    void getFamilyById_exposesPersonalProfileIdAndMetadataWhenGrantExists() {
        FamilyMember requesterMember = member(1L, requester, FamilyRole.OWNER);
        when(familyRepository.findById(FAMILY_ID)).thenReturn(Optional.of(family));
        when(familyMemberRepository.findAllByFamilyIdWithUser(FAMILY_ID)).thenReturn(List.of(requesterMember));
        when(familyMapper.toFamilyDetailResponse(family)).thenReturn(new FamilyDetailResponse());

        FamilyMemberResponse memberResponse = new FamilyMemberResponse();
        memberResponse.setFullName(requester.getFullName());
        when(familyMapper.toFamilyMemberResponse(requesterMember)).thenReturn(memberResponse);

        HealthProfile personalProfile = HealthProfile.builder()
                .fullName("Personal Profile Name")
                .avatarUrl("http://example.com/avatar.png")
                .user(requester)
                .build();
        personalProfile.setId(200L);
        personalProfile.setFamily(null);
        when(healthProfileRepository.findReadableMemberProfiles(FAMILY_ID, List.of(requester.getId())))
                .thenReturn(List.of(personalProfile));
        when(healthProfileRepository.findByFamilyIdAndIsChildTrueAndDeletedAtIsNull(FAMILY_ID))
                .thenReturn(List.of());

        FamilyDetailResponse response = familyService.getFamilyById(FAMILY_ID);

        assertNotNull(response);
        assertEquals(1, response.getMembers().size());
        FamilyMemberResponse firstMember = response.getMembers().get(0);
        assertEquals(200L, firstMember.getProfileId());
        assertEquals("Personal Profile Name", firstMember.getFullName());
        assertEquals("http://example.com/avatar.png", firstMember.getAvatarUrl());
    }

    @Test
    void getFamilyById_prefersFamilyProfileOverSharedPersonalProfile() {
        FamilyMember requesterMember = member(1L, requester, FamilyRole.OWNER);
        FamilyMember targetMember = member(TARGET_MEMBER_ID, targetUser, FamilyRole.MEMBER);
        when(familyRepository.findById(FAMILY_ID)).thenReturn(Optional.of(family));
        when(familyMemberRepository.findAllByFamilyIdWithUser(FAMILY_ID))
                .thenReturn(List.of(requesterMember, targetMember));
        when(familyMapper.toFamilyDetailResponse(family)).thenReturn(new FamilyDetailResponse());
        when(familyMapper.toFamilyMemberResponse(any(FamilyMember.class)))
                .thenAnswer(invocation -> {
                    FamilyMember member = invocation.getArgument(0);
                    FamilyMemberResponse response = new FamilyMemberResponse();
                    response.setId(member.getId());
                    response.setFullName(member.getUser().getFullName());
                    return response;
                });
        when(healthProfileRepository.findByFamilyIdAndIsChildTrueAndDeletedAtIsNull(FAMILY_ID))
                .thenReturn(List.of());

        HealthProfile personalProfile = HealthProfile.builder()
                .fullName("Shared personal profile")
                .user(targetUser)
                .family(null)
                .build();
        personalProfile.setId(201L);

        HealthProfile familyProfile = HealthProfile.builder()
                .fullName("Family-specific profile")
                .user(targetUser)
                .family(family)
                .build();
        familyProfile.setId(202L);

        when(healthProfileRepository.findReadableMemberProfiles(
                FAMILY_ID, List.of(requester.getId(), targetUser.getId())))
                .thenReturn(List.of(personalProfile, familyProfile));

        FamilyDetailResponse response = familyService.getFamilyById(FAMILY_ID);

        FamilyMemberResponse targetResponse = response.getMembers().stream()
                .filter(member -> TARGET_MEMBER_ID == member.getId())
                .findFirst()
                .orElseThrow();
        assertEquals(202L, targetResponse.getProfileId());
        assertEquals("Family-specific profile", targetResponse.getFullName());
    }
    @Test
    void getFamilyById_hidesPersonalProfileIdAndMetadataWhenGrantMissingOrRevoked() {
        FamilyMember requesterMember = member(1L, requester, FamilyRole.OWNER);
        when(familyRepository.findById(FAMILY_ID)).thenReturn(Optional.of(family));
        when(familyMemberRepository.findAllByFamilyIdWithUser(FAMILY_ID)).thenReturn(List.of(requesterMember));
        when(familyMapper.toFamilyDetailResponse(family)).thenReturn(new FamilyDetailResponse());

        FamilyMemberResponse memberResponse = new FamilyMemberResponse();
        memberResponse.setFullName(requester.getFullName());
        when(familyMapper.toFamilyMemberResponse(requesterMember)).thenReturn(memberResponse);

        when(healthProfileRepository.findReadableMemberProfiles(FAMILY_ID, List.of(requester.getId())))
                .thenReturn(List.of());
        when(healthProfileRepository.findByFamilyIdAndIsChildTrueAndDeletedAtIsNull(FAMILY_ID))
                .thenReturn(List.of());

        FamilyDetailResponse response = familyService.getFamilyById(FAMILY_ID);

        assertNotNull(response);
        assertEquals(1, response.getMembers().size());
        FamilyMemberResponse firstMember = response.getMembers().get(0);
        assertNull(firstMember.getProfileId());
        assertEquals(requester.getFullName(), firstMember.getFullName());
    }

    @Test
    void getFamilyById_dependentMemberResponseIdIsNull() {
        FamilyMember requesterMember = member(1L, requester, FamilyRole.OWNER);
        when(familyRepository.findById(FAMILY_ID)).thenReturn(Optional.of(family));
        when(familyMemberRepository.findAllByFamilyIdWithUser(FAMILY_ID)).thenReturn(List.of(requesterMember));
        when(familyMapper.toFamilyDetailResponse(family)).thenReturn(new FamilyDetailResponse());

        FamilyMemberResponse memberResponse = new FamilyMemberResponse();
        memberResponse.setId(1L);
        memberResponse.setFullName(requester.getFullName());
        when(familyMapper.toFamilyMemberResponse(requesterMember)).thenReturn(memberResponse);

        HealthProfile childProfile = HealthProfile.builder()
                .fullName("Child Profile")
                .isChild(true)
                .user(null)
                .build();
        childProfile.setId(50L);

        when(healthProfileRepository.findReadableMemberProfiles(FAMILY_ID, List.of(requester.getId())))
                .thenReturn(List.of());
        when(healthProfileRepository.findByFamilyIdAndIsChildTrueAndDeletedAtIsNull(FAMILY_ID))
                .thenReturn(List.of(childProfile));

        FamilyDetailResponse response = familyService.getFamilyById(FAMILY_ID);

        assertNotNull(response);
        assertEquals(2, response.getMembers().size());
        FamilyMemberResponse dependentMember = response.getMembers().stream()
                .filter(m -> Boolean.TRUE.equals(m.getIsChild()))
                .findFirst()
                .orElse(null);
        assertNotNull(dependentMember);
        assertNull(dependentMember.getId());
        assertEquals(50L, dependentMember.getProfileId());
        assertEquals("Child Profile", dependentMember.getFullName());
        assertEquals(true, dependentMember.getIsChild());
        assertEquals(true, dependentMember.getIsEditable());
    }

    @Test
    void getFamilyById_dependentMemberResponseNotEditableForMemberRole() {
        FamilyMember requesterMember = member(1L, requester, FamilyRole.MEMBER);
        when(familyRepository.findById(FAMILY_ID)).thenReturn(Optional.of(family));
        when(familyMemberRepository.findAllByFamilyIdWithUser(FAMILY_ID)).thenReturn(List.of(requesterMember));
        when(familyMapper.toFamilyDetailResponse(family)).thenReturn(new FamilyDetailResponse());

        FamilyMemberResponse memberResponse = new FamilyMemberResponse();
        memberResponse.setId(1L);
        memberResponse.setFullName(requester.getFullName());
        when(familyMapper.toFamilyMemberResponse(requesterMember)).thenReturn(memberResponse);

        HealthProfile childProfile = HealthProfile.builder()
                .fullName("Child Profile")
                .isChild(true)
                .user(null)
                .build();
        childProfile.setId(50L);

        when(healthProfileRepository.findReadableMemberProfiles(FAMILY_ID, List.of(requester.getId())))
                .thenReturn(List.of());
        when(healthProfileRepository.findByFamilyIdAndIsChildTrueAndDeletedAtIsNull(FAMILY_ID))
                .thenReturn(List.of(childProfile));

        FamilyDetailResponse response = familyService.getFamilyById(FAMILY_ID);

        assertNotNull(response);
        assertEquals(2, response.getMembers().size());
        FamilyMemberResponse dependentMember = response.getMembers().stream()
                .filter(m -> Boolean.TRUE.equals(m.getIsChild()))
                .findFirst()
                .orElse(null);
        assertNotNull(dependentMember);
        assertNull(dependentMember.getId());
        assertEquals(50L, dependentMember.getProfileId());
        assertEquals("Child Profile", dependentMember.getFullName());
        assertEquals(true, dependentMember.getIsChild());
        assertEquals(false, dependentMember.getIsEditable());
    }
    @Test
    void updateMemberRole_findsTargetMemberAppliesRequestedNonOwnerRoleAndSaves() {
        FamilyMember requesterMember = member(1L, requester, FamilyRole.OWNER);
        FamilyMember targetMember = member(TARGET_MEMBER_ID, targetUser, FamilyRole.MEMBER);
        when(familyMemberRepository.findByFamilyIdAndUserId(FAMILY_ID, requester.getId()))
                .thenReturn(Optional.of(requesterMember));
        when(familyMemberRepository.findById(TARGET_MEMBER_ID)).thenReturn(Optional.of(targetMember));

        UpdateRoleRequest request = UpdateRoleRequest.builder()
                .role(FamilyRole.ADMIN)
                .build();

        familyService.updateMemberRole(FAMILY_ID, TARGET_MEMBER_ID, request);

        assertEquals(FamilyRole.ADMIN, targetMember.getRole());
        verify(familyMemberRepository).save(targetMember);
        FamilyLifecycleAuditLog audit = captureAudit();
        assertEquals(FamilyLifecycleAction.ROLE_CHANGED, audit.getAction());
        assertEquals(targetUser.getId(), audit.getTargetUser().getId());
        assertEquals(FamilyRole.MEMBER, audit.getPreviousRole());
        assertEquals(FamilyRole.ADMIN, audit.getNewRole());
    }

    @Test
    void removeMember_findsTargetMemberAndCompletesRemovalContract() {
        FamilyMember requesterMember = member(1L, requester, FamilyRole.OWNER);
        FamilyMember targetMember = member(TARGET_MEMBER_ID, targetUser, FamilyRole.MEMBER);
        when(familyRepository.findByIdForUpdate(FAMILY_ID)).thenReturn(Optional.of(family));
        when(familyMemberRepository.findByFamilyIdAndUserId(FAMILY_ID, requester.getId()))
                .thenReturn(Optional.of(requesterMember));
        when(familyMemberRepository.findById(TARGET_MEMBER_ID)).thenReturn(Optional.of(targetMember));

        familyService.removeMember(FAMILY_ID, TARGET_MEMBER_ID);

        verify(profilePrivacyGrantRepository)
                .revokePersonalProfileGrants(eq(FAMILY_ID), eq(targetUser.getId()), any());
        verify(familyMemberRepository).delete(targetMember);
        FamilyLifecycleAuditLog audit = captureAudit();
        assertEquals(FamilyLifecycleAction.MEMBER_REMOVED, audit.getAction());
        assertEquals(targetUser.getId(), audit.getTargetUser().getId());
        assertEquals(FamilyRole.MEMBER, audit.getPreviousRole());
    }

    private FamilyLifecycleAuditLog captureAudit() {
        ArgumentCaptor<FamilyLifecycleAuditLog> captor = ArgumentCaptor.forClass(FamilyLifecycleAuditLog.class);
        verify(familyLifecycleAuditLogRepository).save(captor.capture());
        return captor.getValue();
    }

    @Test
    void createFamily_batchesPrivacyGrantProvisioningAndRestoresRevokedAccess() {
        HealthProfile firstProfile = HealthProfile.builder()
                .user(requester)
                .isChild(false)
                .build();
        firstProfile.setId(101L);
        HealthProfile secondProfile = HealthProfile.builder()
                .user(requester)
                .isChild(false)
                .build();
        secondProfile.setId(102L);

        ProfilePrivacyGrant existingGrant = ProfilePrivacyGrant.builder()
                .profile(firstProfile)
                .family(family)
                .accessLevel(PrivacyAccessLevel.EDIT)
                .revokedAt(Instant.now())
                .build();

        when(familyRepository.existsByJoinCode(anyString())).thenReturn(false);
        when(familyRepository.save(any(Family.class))).thenAnswer(invocation -> {
            Family savedFamily = invocation.getArgument(0);
            savedFamily.setId(FAMILY_ID);
            return savedFamily;
        });
        when(healthProfileRepository.findByUserIdAndDeletedAtIsNull(requester.getId()))
                .thenReturn(List.of(firstProfile, secondProfile));
        when(profilePrivacyGrantRepository.findAllByFamilyIdAndProfileIdIn(
                eq(FAMILY_ID), eq(List.of(101L, 102L))))
                .thenReturn(List.of(existingGrant));
        when(familyMapper.toFamilyResponse(any(Family.class))).thenReturn(null);

        familyService.createFamily(CreateFamilyRequest.builder()
                .name("New family")
                .build());

        verify(profilePrivacyGrantRepository).findAllByFamilyIdAndProfileIdIn(
                eq(FAMILY_ID), eq(List.of(101L, 102L)));
        verify(profilePrivacyGrantRepository, never()).findByProfileIdAndFamilyId(any(), any());
        ArgumentCaptor<List<ProfilePrivacyGrant>> grantsCaptor = ArgumentCaptor.forClass(List.class);
        verify(profilePrivacyGrantRepository).saveAll(grantsCaptor.capture());
        List<ProfilePrivacyGrant> grants = grantsCaptor.getValue();
        assertEquals(2, grants.size());
        assertEquals(PrivacyAccessLevel.VIEW, grants.get(0).getAccessLevel());
        assertNull(grants.get(0).getRevokedAt());
        assertEquals(secondProfile, grants.get(1).getProfile());
    }

    @Test
    void createFamily_rejectsInvalidNameBeforeAuthenticationOrPersistence() {
        assertThrows(BadRequestException.class, () -> familyService.createFamily(
                CreateFamilyRequest.builder().name("x".repeat(101)).build()));

        verifyNoInteractions(familyRepository, familyMemberRepository,
                userRepository, profilePrivacyGrantRepository);
    }

    @Test
    void inviteMember_rejectsInvalidEmailBeforeAuthenticationOrLocking() {
        assertThrows(BadRequestException.class, () -> familyService.inviteMember(
                FAMILY_ID,
                InviteMemberRequest.builder().email("invalid-email").build()));

        verifyNoInteractions(familyRepository, familyMemberRepository,
                userRepository, familyInvitationRepository);
    }
    private FamilyInvitation invitation(Long id, User sender, InvitationStatus status) {
        FamilyInvitation invitation = FamilyInvitation.builder()
                .family(family)
                .sender(sender)
                .recipientEmail("recipient@example.com")
                .role(FamilyRole.MEMBER)
                .status(status)
                .expiresAt(Instant.now().plusSeconds(86400))
                .build();
        invitation.setId(id);
        return invitation;
    }

    private User user(Long id, String email) {
        User user = User.builder()
                .email(email)
                .passwordHash("hash")
                .fullName("Test User")
                .build();
        user.setId(id);
        return user;
    }

    private FamilyMember member(Long id, User user, FamilyRole role) {
        FamilyMember member = FamilyMember.builder()
                .family(family)
                .user(user)
                .role(role)
                .build();
        member.setId(id);
        return member;
    }
}
