package com.medicare.backend.features.family.service.impl;

import com.medicare.backend.core.api.PageResponse;
import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.core.exception.DuplicateResourceException;
import com.medicare.backend.core.exception.ResourceNotFoundException;
import com.medicare.backend.core.exception.UnauthorizedException;
import com.medicare.backend.core.security.AuthenticationContext;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.repository.UserRepository;
import com.medicare.backend.features.family.dto.request.CreateFamilyRequest;
import com.medicare.backend.features.family.dto.request.InviteMemberRequest;
import com.medicare.backend.features.family.dto.request.JoinFamilyByCodeRequest;
import com.medicare.backend.features.family.dto.request.UpdateInvitationRequest;
import com.medicare.backend.features.family.dto.request.UpdateRoleRequest;
import com.medicare.backend.features.family.dto.request.TransferOwnershipRequest;
import com.medicare.backend.features.family.dto.response.FamilyDetailResponse;
import com.medicare.backend.features.family.dto.response.FamilyInvitationResponse;
import com.medicare.backend.features.family.dto.response.FamilyJoinCodeResponse;
import com.medicare.backend.features.family.dto.response.FamilyMemberResponse;
import com.medicare.backend.features.family.dto.response.FamilyResponse;
import com.medicare.backend.features.family.dto.response.FamilySummaryResponse;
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
import com.medicare.backend.features.family.service.FamilyService;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import com.medicare.backend.features.healthprofile.repository.HealthProfileRepository;
import com.medicare.backend.features.healthprofile.entity.ProfilePrivacyGrant;
import com.medicare.backend.features.healthprofile.enums.PrivacyAccessLevel;
import com.medicare.backend.features.healthprofile.repository.ProfilePrivacyGrantRepository;
import com.medicare.backend.features.notification.enums.NotificationType;
import com.medicare.backend.features.notification.service.NotificationService;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.MultiFormatWriter;
import com.google.zxing.client.j2se.BufferedImageLuminanceSource;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.common.HybridBinarizer;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class FamilyServiceImpl implements FamilyService {

    private static final int MIN_FAMILY_NAME_LENGTH = 2;
    private static final int MAX_FAMILY_NAME_LENGTH = 100;
    private static final int MAX_INVITE_EMAIL_LENGTH = 255;
    private static final java.util.regex.Pattern EMAIL_PATTERN = java.util.regex.Pattern.compile(
            "^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");

    private static final String JOIN_CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int JOIN_CODE_LENGTH = 6;
    private static final java.util.regex.Pattern JOIN_CODE_PATTERN = java.util.regex.Pattern.compile(
            "[A-HJ-NP-Z2-9]{" + JOIN_CODE_LENGTH + "}");
    private static final int JOIN_CODE_TTL_DAYS = 7;
    private static final int MAX_JOIN_CODE_GENERATION_ATTEMPTS = 32;
    private static final long MAX_QR_IMAGE_BYTES = 2L * 1024 * 1024;
    private static final int MAX_QR_IMAGE_DIMENSION = 4096;
    private static final long JOIN_CODE_ADVISORY_LOCK_KEY = 0x4D45444943415245L;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final FamilyRepository familyRepository;
    private final FamilyMemberRepository familyMemberRepository;
    private final FamilyInvitationRepository familyInvitationRepository;
    private final UserRepository userRepository;
    private final FamilyMapper familyMapper;
    private final HealthProfileRepository healthProfileRepository;
    private final ProfilePrivacyGrantRepository profilePrivacyGrantRepository;
    private final FamilyLifecycleAuditLogRepository familyLifecycleAuditLogRepository;
    private final NotificationService notificationService;

    @Value("${app.family.invitation-ttl-days:7}")
    private long invitationTtlDays = 7L;

    @PostConstruct
    void validateInvitationTtl() {
        if (invitationTtlDays <= 0) {
            throw new IllegalStateException("app.family.invitation-ttl-days must be positive");
        }
    }

    private User getCurrentUser() {
        String email = AuthenticationContext.requireName();
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new UnauthorizedException("Vui lòng đăng nhập"));
    }

    @Override
    @Transactional(readOnly = true)
    public FamilyDetailResponse getMyFamily() {
        User currentUser = getCurrentUser();
        Long activeFamilyId = FamilyRequestContext.getFamilyId();
        if (activeFamilyId == null) {
            throw new BadRequestException("Vui lòng chọn gia đình đang hoạt động trước khi truy cập endpoint này");
        }
        return getFamilyDetailInternal(activeFamilyId, currentUser);
    }

    @Override
    @Transactional(readOnly = true)
    public List<FamilySummaryResponse> getMyFamilies() {
        User currentUser = getCurrentUser();
        List<FamilyMember> memberships = familyMemberRepository.findAllByUserIdWithFamily(currentUser.getId());

        return toFamilySummaryResponses(memberships);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<FamilySummaryResponse> getMyFamiliesPage(Pageable pageable) {
        User currentUser = getCurrentUser();
        Page<FamilyMember> page = familyMemberRepository.findPageByUserIdWithFamily(currentUser.getId(), pageable);
        Map<Long, Long> memberCounts = countFamilyMembers(page.getContent());
        return PageResponse.of(page.map(member -> toFamilySummaryResponse(member, memberCounts)));
    }

    private List<FamilySummaryResponse> toFamilySummaryResponses(List<FamilyMember> memberships) {
        Map<Long, Long> memberCounts = countFamilyMembers(memberships);
        return memberships.stream()
                .map(member -> toFamilySummaryResponse(member, memberCounts))
                .collect(Collectors.toList());
    }

    private Map<Long, Long> countFamilyMembers(List<FamilyMember> memberships) {
        List<Long> familyIds = memberships.stream()
                .map(FamilyMember::getFamily)
                .filter(Objects::nonNull)
                .map(Family::getId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<Long, Long> memberCounts = new HashMap<>();
        if (!familyIds.isEmpty()) {
            for (FamilyMemberCountProjection summary : familyMemberRepository.countByFamilyIdIn(familyIds)) {
                memberCounts.put(summary.getFamilyId(), summary.getCount() != null ? summary.getCount() : 0L);
            }
        }
        return memberCounts;
    }

    private FamilySummaryResponse toFamilySummaryResponse(
            FamilyMember membership,
            Map<Long, Long> memberCounts) {
        Family family = membership.getFamily();
        long memberCount = memberCounts.getOrDefault(family.getId(), 0L);
        return FamilySummaryResponse.builder()
                    .id(family.getId())
                    .name(family.getName())
                    .memberCount(Math.toIntExact(memberCount))
                    .myRole(membership.getRole())
                    .ownerName(family.getOwner().getFullName())
                    .build();
    }

    @Override
    @Transactional
    public FamilyResponse createFamily(CreateFamilyRequest request) {
        if (request == null) {
            throw new BadRequestException("Family create request is required");
        }
        String familyName = requireFamilyName(request.getName());
        User currentUser = getCurrentUser();
        // Multi-family support: users may create multiple families without restriction

        Family family = Family.builder()
                .name(familyName)
                .owner(currentUser)
                .build();

        ensureJoinCode(family);
        family = familyRepository.save(family);

        FamilyMember member = FamilyMember.builder()
                .family(family)
                .user(currentUser)
                .role(FamilyRole.OWNER)
                .build();

        familyMemberRepository.save(Objects.requireNonNull(member));
        provisionViewGrantsForFamily(currentUser, family);

        return familyMapper.toFamilyResponse(family);
    }

    @Override
    @Transactional
    public FamilyDetailResponse getFamilyById(Long id) {
        requirePositiveFamilyId(id);
        User currentUser = getCurrentUser();
        return getFamilyDetailInternal(id, currentUser);
    }

    private FamilyDetailResponse getFamilyDetailInternal(Long id, User currentUser) {
        requirePositiveFamilyId(id);
        List<FamilyMember> members = familyMemberRepository.findAllByFamilyIdWithUser(id);
        FamilyMember currentMember = members.stream()
                .filter(m -> m.getUser() != null && m.getUser().getId() != null && m.getUser().getId().equals(currentUser.getId()))
                .findFirst()
                .orElseThrow(() -> new AccessDeniedException("Bạn không thuộc gia đình này"));

        Family family = familyRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Family", id));

        FamilyRole currentUserRole = currentMember.getRole();

        List<Long> memberUserIds = members.stream()
                .map(FamilyMember::getUser)
                .filter(Objects::nonNull)
                .map(User::getId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<Long, HealthProfile> memberProfiles = new HashMap<>();
        if (!memberUserIds.isEmpty()) {
            for (HealthProfile profile : healthProfileRepository.findReadableMemberProfiles(id, memberUserIds)) {
                if (profile.getUser() == null || profile.getUser().getId() == null) {
                    continue;
                }
                Long userId = profile.getUser().getId();
                if (profile.getFamily() != null && id.equals(profile.getFamily().getId())) {
                    memberProfiles.put(userId, profile);
                } else {
                    memberProfiles.putIfAbsent(userId, profile);
                }
            }
        }

        FamilyDetailResponse response = familyMapper.toFamilyDetailResponse(family);
        List<FamilyMemberResponse> memberResponses = members.stream()
                .map(member -> {
                    HealthProfile profile = memberProfiles.get(member.getUser().getId());
                    FamilyMemberResponse memberResponse = familyMapper.toFamilyMemberResponse(member);
                    memberResponse.setIsChild(false);
                    memberResponse.setIsEditable(member.getUser().getId().equals(currentUser.getId()));
                    if (profile != null) {
                        memberResponse.setProfileId(profile.getId());
                        memberResponse.setFullName(
                                profile.getFullName() != null && !profile.getFullName().isBlank()
                                        ? profile.getFullName()
                                        : (member.getUser().getFullName() != null && !member.getUser().getFullName().isBlank()
                                        ? member.getUser().getFullName()
                                        : member.getUser().getEmail())
                        );
                        if (profile.getAvatarUrl() != null && !profile.getAvatarUrl().isBlank()) {
                            memberResponse.setAvatarUrl(profile.getAvatarUrl());
                        }
                    } else {
                        memberResponse.setFullName(member.getUser().getFullName() != null && !member.getUser().getFullName().isBlank() ? member.getUser().getFullName() : member.getUser().getEmail());
                        memberResponse.setAvatarUrl(member.getUser().getAvatarUrl());
                    }
                    return memberResponse;
                })
                .collect(Collectors.toList());
        List<HealthProfile> dependentProfiles = healthProfileRepository.findByFamilyIdAndIsChildTrueAndDeletedAtIsNull(id);
        List<FamilyMemberResponse> dependentResponses = dependentProfiles.stream()
                .map(profile -> {
                    FamilyMemberResponse r = new FamilyMemberResponse();
                    r.setId(null);
                    r.setProfileId(profile.getId());
                    r.setFullName(profile.getFullName());
                    r.setAvatarUrl(profile.getAvatarUrl());
                    r.setRole(com.medicare.backend.features.family.enums.FamilyRole.MEMBER);
                    r.setJoinedAt(profile.getCreatedAt() != null ? profile.getCreatedAt() : java.time.Instant.now());
                    r.setIsChild(true);
                    r.setIsEditable(currentUserRole == FamilyRole.OWNER || currentUserRole == FamilyRole.ADMIN);
                    return r;
                }).collect(Collectors.toList());

        memberResponses.addAll(dependentResponses);
        response.setMembers(memberResponses);

        return response;
    }

    @Override
    @Transactional
    public void inviteMember(Long familyId, InviteMemberRequest request) {
        requirePositiveFamilyId(familyId);
        if (request == null) {
            throw new BadRequestException("Family invitation request is required");
        }
        String email = requireInviteEmail(request.getEmail());
        User currentUser = getCurrentUser();
        Family family = lockFamily(familyId);

        assertCanManageFamily(familyId, currentUser.getId());

        User recipient = userRepository.findByEmail(email).orElse(null);
        if (recipient != null && familyMemberRepository.existsByFamilyIdAndUserId(familyId, recipient.getId())) {
            throw new DuplicateResourceException("Thành viên đã tồn tại trong gia đình này");
        }
        if (familyInvitationRepository.existsByFamily_IdAndRecipientEmailIgnoreCaseAndStatusAndExpiresAtAfter(
                familyId,
                email,
                InvitationStatus.PENDING,
                Instant.now()
        )) {
            throw new DuplicateResourceException("Email này đã có lời mời đang chờ xử lý");
        }

        FamilyInvitation invitation = FamilyInvitation.builder()
                .family(family)
                .sender(currentUser)
                .recipient(recipient)
                .recipientEmail(email)
                .role(normalizeJoinRole(request.getRole()))
                .status(InvitationStatus.PENDING)
                .expiresAt(Instant.now().plus(invitationTtlDays, ChronoUnit.DAYS))
                .build();

        FamilyInvitation savedInvitation = familyInvitationRepository.save(invitation);
        notifyInvitationCreated(savedInvitation);
    }

    @Override
    @Transactional(readOnly = true)
    public List<FamilyInvitationResponse> getReceivedInvitations() {
        User currentUser = getCurrentUser();
        return familyInvitationRepository.findReceivedInvitations(
                currentUser.getId(),
                currentUser.getEmail(),
                InvitationStatus.PENDING,
                Instant.now()
        ).stream()
                .map(this::toInvitationResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<FamilyInvitationResponse> getReceivedInvitationsPage(Pageable pageable) {
        User currentUser = getCurrentUser();
        return PageResponse.of(familyInvitationRepository.findReceivedInvitationsPage(
                currentUser.getId(),
                currentUser.getEmail(),
                InvitationStatus.PENDING,
                Instant.now(),
                pageable
        ).map(this::toInvitationResponse));
    }

    @Override
    @Transactional(readOnly = true)
    public List<FamilyInvitationResponse> getSentInvitations() {
        User currentUser = getCurrentUser();
        return familyInvitationRepository.findAllBySenderIdForDisplay(
                currentUser.getId(),
                InvitationStatus.PENDING,
                Instant.now()
        ).stream()
                .map(this::toInvitationResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<FamilyInvitationResponse> getSentInvitationsPage(Pageable pageable) {
        User currentUser = getCurrentUser();
        return PageResponse.of(familyInvitationRepository.findSentInvitationsPage(
                currentUser.getId(),
                InvitationStatus.PENDING,
                Instant.now(),
                pageable
        ).map(this::toInvitationResponse));
    }

    @Override
    @Transactional
    public void handleInvitation(Long invitationId, UpdateInvitationRequest request) {
        requirePositiveInvitationId(invitationId);
        if (request == null) {
            throw new BadRequestException("Invitation update request is required");
        }
        User currentUser = getCurrentUser();
        FamilyInvitation initialInvitation = familyInvitationRepository.findById(invitationId)
                .orElseThrow(() -> new ResourceNotFoundException("Invitation", invitationId));
        Family family = lockFamily(initialInvitation.getFamily().getId());
        FamilyInvitation invitation = familyInvitationRepository.findByIdForUpdate(invitationId)
                .orElseThrow(() -> new ResourceNotFoundException("Invitation", invitationId));

        boolean belongsToCurrentUser = invitation.getRecipient() != null
                && invitation.getRecipient().getId().equals(currentUser.getId());
        boolean invitedByEmail = invitation.getRecipient() == null
                && invitation.getRecipientEmail().equalsIgnoreCase(currentUser.getEmail());

        if (!belongsToCurrentUser && !invitedByEmail) {
            throw new AccessDeniedException("Bạn không có quyền xử lý lời mời này");
        }

        if (isInvitationExpired(invitation)) {
            expireInvitation(invitation, family, currentUser);
            throw new BadRequestException("Lời mời đã hết hạn");
        }

        if (invitation.getStatus() == InvitationStatus.EXPIRED) {
            throw new BadRequestException("Lời mời đã hết hạn");
        }
        if (invitation.getStatus() != InvitationStatus.PENDING) {
            throw new BadRequestException("Lời mời này đã được xử lý");
        }

        if (request.getStatus() != InvitationStatus.ACCEPTED
                && request.getStatus() != InvitationStatus.REJECTED) {
            throw new BadRequestException("Trạng thái xử lý lời mời không hợp lệ");
        }

        if (request.getStatus() == InvitationStatus.ACCEPTED) {
            boolean alreadyMember = familyMemberRepository.existsByFamilyIdAndUserId(family.getId(), currentUser.getId());
            if (!alreadyMember) {
                addMemberIfMissing(family, currentUser, invitation.getRole());
            }
            if (invitation.getRecipient() == null) {
                invitation.setRecipient(currentUser);
            }
        }

        FamilyLifecycleAction action = request.getStatus() == InvitationStatus.ACCEPTED
                ? FamilyLifecycleAction.INVITATION_ACCEPTED
                : FamilyLifecycleAction.INVITATION_REJECTED;
        invitation.setStatus(request.getStatus());
        FamilyInvitation savedInvitation = familyInvitationRepository.save(invitation);
        recordLifecycleAudit(
                family,
                currentUser,
                invitation.getRecipient() != null ? invitation.getRecipient() : currentUser,
                action,
                invitation.getRole(),
                request.getStatus() == InvitationStatus.ACCEPTED ? invitation.getRole() : null,
                invitation.getId()
        );
        notifyInvitationHandled(savedInvitation, currentUser);
    }

    @Override
    @Transactional
    public FamilyJoinCodeResponse getJoinCode() {
        User currentUser = getCurrentUser();
        FamilyMember member = getActiveFamilyMember(currentUser);
        Family family = lockFamily(member.getFamily().getId());
        assertCanManageFamily(family.getId(), currentUser.getId());
        ensureJoinCode(family);
        family = familyRepository.save(family);
        return toJoinCodeResponse(family);
    }

    @Override
    @Transactional
    public FamilyJoinCodeResponse rotateJoinCode() {
        User currentUser = getCurrentUser();
        FamilyMember member = getActiveFamilyMember(currentUser);
        Family family = lockFamily(member.getFamily().getId());
        assertCanManageFamily(family.getId(), currentUser.getId());
        family.setJoinCode(generateUniqueJoinCode());
        family.setJoinCodeExpiresAt(Instant.now().plus(JOIN_CODE_TTL_DAYS, ChronoUnit.DAYS));
        family = familyRepository.save(family);
        return toJoinCodeResponse(family);
    }

    @Override
    @Transactional
    public FamilyDetailResponse joinByCode(JoinFamilyByCodeRequest request) {
        if (request == null) {
            throw new BadRequestException("Family join request is required");
        }
        // Multi-family support: users may join additional families without restriction
        String joinCode = normalizeJoinCode(request.getJoinCode());
        User currentUser = getCurrentUser();

        Family family = familyRepository.findByJoinCodeForUpdate(joinCode)
                .orElseThrow(() -> new ResourceNotFoundException("Family", "joinCode", joinCode));

        if (family.getJoinCodeExpiresAt() != null && family.getJoinCodeExpiresAt().isBefore(Instant.now())) {
            throw new BadRequestException("Mã gia đình đã hết hạn");
        }

        boolean wasMember = familyMemberRepository.existsByFamilyIdAndUserId(family.getId(), currentUser.getId());
        addMemberIfMissing(family, currentUser, normalizeJoinRole(request.getRole()));
        if (!wasMember) {
            notifyFamilyManagersMemberJoined(family, currentUser);
        }
        return getFamilyById(family.getId());
    }

    @Override
    @Transactional
    public FamilyDetailResponse joinByQr(MultipartFile image, FamilyRole role) {
        String qrPayload = decodeQrPayload(image);
        JoinFamilyByCodeRequest request = JoinFamilyByCodeRequest.builder()
                .joinCode(extractJoinCode(qrPayload))
                .role(role)
                .build();
        return joinByCode(request);
    }

    @Override
    @Transactional
    public void updateMemberRole(Long familyId, Long memberId, UpdateRoleRequest request) {
        requirePositiveFamilyId(familyId);
        requirePositiveMemberId(memberId);
        if (request == null) {
            throw new BadRequestException("Family role update request is required");
        }
        User currentUser = getCurrentUser();
        Family family = lockFamily(familyId);

        FamilyMember requester = familyMemberRepository.findByFamilyIdAndUserId(familyId, currentUser.getId())
                .orElseThrow(() -> new AccessDeniedException("Bạn không thuộc gia đình này"));

        if (requester.getRole() != FamilyRole.OWNER && requester.getRole() != FamilyRole.ADMIN) {
            throw new AccessDeniedException("Chỉ chủ gia đình và quản trị viên mới có quyền cập nhật vai trò");
        }

        if (request.getRole() == null) {
            throw new BadRequestException("Vai trò không hợp lệ");
        }

        FamilyMember targetMember = familyMemberRepository.findById(memberId)
                .orElseThrow(() -> new ResourceNotFoundException("FamilyMember", memberId));

        if (!targetMember.getFamily().getId().equals(familyId)) {
            throw new BadRequestException("Thành viên không thuộc gia đình này");
        }

        if (request.getRole() == FamilyRole.OWNER || targetMember.getRole() == FamilyRole.OWNER) {
            throw new BadRequestException("Không thể thay đổi vai trò chủ gia đình bằng chức năng này");
        }

        if (requester.getRole() == FamilyRole.ADMIN && targetMember.getRole() != FamilyRole.MEMBER) {
            throw new AccessDeniedException("Quản trị viên chỉ có thể cập nhật vai trò thành viên thường");
        }

        FamilyRole previousRole = targetMember.getRole();
        targetMember.setRole(request.getRole());
        familyMemberRepository.save(targetMember);
        recordLifecycleAudit(
                family,
                currentUser,
                targetMember.getUser(),
                FamilyLifecycleAction.ROLE_CHANGED,
                previousRole,
                targetMember.getRole(),
                null
        );
    }

    @Override
    @Transactional
    public void leaveFamily(Long familyId) {
        requirePositiveFamilyId(familyId);
        User currentUser = getCurrentUser();
        Family family = lockFamily(familyId);
        FamilyMember membership = familyMemberRepository
                .findByFamilyIdAndUserId(familyId, currentUser.getId())
                .orElseThrow(() -> new AccessDeniedException("Bạn không thuộc gia đình này"));

        if (membership.getRole() == FamilyRole.OWNER
                || family.getOwner().getId().equals(currentUser.getId())) {
            throw new BadRequestException("Chủ gia đình phải chuyển quyền sở hữu trước khi rời gia đình");
        }

        revokeFamilyProfileVisibility(familyId, currentUser.getId());
        familyMemberRepository.delete(membership);
        recordLifecycleAudit(
                family,
                currentUser,
                currentUser,
                FamilyLifecycleAction.MEMBER_LEFT,
                membership.getRole(),
                null,
                null
        );
    }

    @Override
    @Transactional
    public void removeMember(Long familyId, Long memberId) {
        requirePositiveFamilyId(familyId);
        requirePositiveMemberId(memberId);
        User currentUser = getCurrentUser();
        Family family = lockFamily(familyId);
        FamilyMember requester = requireMembership(familyId, currentUser.getId());

        if (requester.getRole() != FamilyRole.OWNER && requester.getRole() != FamilyRole.ADMIN) {
            throw new AccessDeniedException("Bạn không có quyền xóa thành viên");
        }

        FamilyMember target = familyMemberRepository.findById(memberId)
                .orElseThrow(() -> new ResourceNotFoundException("FamilyMember", memberId));

        if (!target.getFamily().getId().equals(familyId)) {
            throw new BadRequestException("Thành viên không thuộc gia đình này");
        }
        if (target.getUser().getId().equals(currentUser.getId())) {
            throw new BadRequestException("Hãy sử dụng chức năng rời gia đình cho tài khoản của bạn");
        }
        if (target.getRole() == FamilyRole.OWNER
                || family.getOwner().getId().equals(target.getUser().getId())) {
            throw new BadRequestException("Không thể xóa chủ gia đình");
        }
        if (requester.getRole() == FamilyRole.ADMIN && target.getRole() != FamilyRole.MEMBER) {
            throw new AccessDeniedException("Quản trị viên chỉ có thể xóa thành viên thường");
        }
        revokeFamilyProfileVisibility(familyId, target.getUser().getId());
        familyMemberRepository.delete(target);
        recordLifecycleAudit(
                family,
                currentUser,
                target.getUser(),
                FamilyLifecycleAction.MEMBER_REMOVED,
                target.getRole(),
                null,
                null
        );
        notifyMemberRemoved(family, currentUser, target.getUser());
    }

    @Override
    @Transactional
    public void transferOwnership(Long familyId, TransferOwnershipRequest request) {
        requirePositiveFamilyId(familyId);
        if (request == null) {
            throw new BadRequestException("Ownership transfer request is required");
        }
        requirePositiveMemberId(request.getTargetMemberId());
        User currentUser = getCurrentUser();
        Family family = lockFamily(familyId);
        FamilyMember currentOwner = requireMembership(familyId, currentUser.getId());

        if (!family.getOwner().getId().equals(currentUser.getId())
                || currentOwner.getRole() != FamilyRole.OWNER) {
            throw new AccessDeniedException("Chỉ chủ gia đình hiện tại mới có thể chuyển quyền sở hữu");
        }

        FamilyMember nextOwner = familyMemberRepository.findById(request.getTargetMemberId())
                .orElseThrow(() -> new ResourceNotFoundException("FamilyMember", request.getTargetMemberId()));
        if (!nextOwner.getFamily().getId().equals(familyId)) {
            throw new BadRequestException("Thành viên nhận quyền không thuộc gia đình này");
        }
        if (nextOwner.getUser().getId().equals(currentUser.getId())) {
            throw new BadRequestException("Tài khoản này đã là chủ gia đình");
        }

        FamilyRole previousRole = nextOwner.getRole();
        currentOwner.setRole(FamilyRole.ADMIN);
        nextOwner.setRole(FamilyRole.OWNER);
        family.setOwner(nextOwner.getUser());
        familyMemberRepository.save(currentOwner);
        familyMemberRepository.save(nextOwner);
        familyRepository.save(family);
        recordLifecycleAudit(
                family,
                currentUser,
                nextOwner.getUser(),
                FamilyLifecycleAction.OWNERSHIP_TRANSFERRED,
                previousRole,
                FamilyRole.OWNER,
                null
        );
        notifyOwnershipReceived(family, currentUser, nextOwner.getUser());
    }

    @Override
    @Transactional
    public void cancelInvitation(Long familyId, Long invitationId) {
        requirePositiveFamilyId(familyId);
        requirePositiveInvitationId(invitationId);
        User currentUser = getCurrentUser();
        Family family = lockFamily(familyId);
        FamilyInvitation invitation = familyInvitationRepository.findByIdForUpdate(invitationId)
                .orElseThrow(() -> new ResourceNotFoundException("Invitation", invitationId));

        if (!invitation.getFamily().getId().equals(familyId)) {
            throw new BadRequestException("Lời mời không thuộc gia đình này");
        }
        FamilyMember requester = requireMembership(familyId, currentUser.getId());
        boolean isSender = invitation.getSender().getId().equals(currentUser.getId());
        boolean isManager = requester.getRole() == FamilyRole.OWNER || requester.getRole() == FamilyRole.ADMIN;
        if (!isSender && !isManager) {
            throw new AccessDeniedException("Bạn không có quyền hủy lời mời này");
        }
        if (isInvitationExpired(invitation)) {
            expireInvitation(invitation, family, currentUser);
            throw new BadRequestException("Lời mời đã hết hạn");
        }
        if (invitation.getStatus() == InvitationStatus.EXPIRED) {
            throw new BadRequestException("Lời mời đã hết hạn");
        }
        if (invitation.getStatus() != InvitationStatus.PENDING) {
            throw new BadRequestException("Chỉ có thể hủy lời mời đang chờ xử lý");
        }

        invitation.setStatus(InvitationStatus.CANCELLED);
        familyInvitationRepository.save(invitation);
        recordLifecycleAudit(
                family,
                currentUser,
                invitation.getRecipient(),
                FamilyLifecycleAction.INVITATION_CANCELLED,
                invitation.getRole(),
                null,
                invitation.getId()
        );
    }

    private boolean isInvitationExpired(FamilyInvitation invitation) {
        return invitation.getStatus() == InvitationStatus.PENDING
                && (invitation.getExpiresAt() == null
                || !invitation.getExpiresAt().isAfter(Instant.now()));
    }

    private void expireInvitation(FamilyInvitation invitation, Family family, User actor) {
        invitation.setStatus(InvitationStatus.EXPIRED);
        familyInvitationRepository.save(invitation);
        recordLifecycleAudit(
                family,
                actor,
                invitation.getRecipient() != null ? invitation.getRecipient() : actor,
                FamilyLifecycleAction.INVITATION_EXPIRED,
                invitation.getRole(),
                null,
                invitation.getId()
        );
    }

    private FamilyMember getCurrentFamilyMember(User currentUser) {
        Long activeFamilyId = FamilyRequestContext.getFamilyId();
        if (activeFamilyId != null) {
            return familyMemberRepository.findByFamilyIdAndUserId(activeFamilyId, currentUser.getId())
                    .orElseThrow(() -> new AccessDeniedException("Bạn không thuộc gia đình này"));
        }
        List<FamilyMember> memberships = familyMemberRepository.findAllByUserId(currentUser.getId());
        if (memberships.isEmpty()) {
            throw new ResourceNotFoundException("Family", "userId", String.valueOf(currentUser.getId()));
        }
        if (memberships.size() > 1) {
            throw new BadRequestException("Vui lòng chọn gia đình đang hoạt động trước khi thực hiện thao tác này");
        }
        return memberships.get(0);
    }

    private FamilyMember getActiveFamilyMember(User currentUser) {
        Long activeFamilyId = FamilyRequestContext.getFamilyId();
        if (activeFamilyId != null) {
            return familyMemberRepository.findByFamilyIdAndUserId(activeFamilyId, currentUser.getId())
                    .orElseThrow(() -> new AccessDeniedException("Bạn không thuộc gia đình này"));
        }
        return getCurrentFamilyMember(currentUser);
    }

    private void assertCanManageFamily(Long familyId, Long userId) {
        FamilyMember member = familyMemberRepository.findByFamilyIdAndUserId(familyId, userId)
                .orElseThrow(() -> new AccessDeniedException("Bạn không thuộc gia đình này"));
        assertCanManageFamily(member);
    }

    private void assertCanManageFamily(FamilyMember member) {
        if (member == null || (member.getRole() != FamilyRole.OWNER && member.getRole() != FamilyRole.ADMIN)) {
            throw new AccessDeniedException("Chỉ chủ gia đình và quản trị viên mới có quyền quản lý lời mời");
        }
    }

    private Family lockFamily(Long familyId) {
        requirePositiveFamilyId(familyId);

        return familyRepository.findByIdForUpdate(familyId)
                .orElseThrow(() -> new ResourceNotFoundException("Family", familyId));
    }

    private void requirePositiveFamilyId(Long familyId) {
        if (familyId == null || familyId <= 0L) {
            throw new BadRequestException("Family id must be positive");
        }
    }

    private void requirePositiveMemberId(Long memberId) {
        if (memberId == null || memberId <= 0L) {
            throw new BadRequestException("Family member id must be positive");
        }
    }

    private void requirePositiveInvitationId(Long invitationId) {
        if (invitationId == null || invitationId <= 0L) {
            throw new BadRequestException("Invitation id must be positive");
        }
    }

    private FamilyMember requireMembership(Long familyId, Long userId) {
        return familyMemberRepository.findByFamilyIdAndUserId(familyId, userId)
                .orElseThrow(() -> new AccessDeniedException("Bạn không thuộc gia đình này"));
    }

    private void revokeFamilyProfileVisibility(Long familyId, Long userId) {
        profilePrivacyGrantRepository.revokePersonalProfileGrants(familyId, userId, Instant.now());
    }

    private void recordLifecycleAudit(
            Family family,
            User actor,
            User targetUser,
            FamilyLifecycleAction action,
            FamilyRole previousRole,
            FamilyRole newRole,
            Long invitationId
    ) {
        familyLifecycleAuditLogRepository.save(FamilyLifecycleAuditLog.builder()
                .family(family)
                .actor(actor)
                .targetUser(targetUser)
                .invitationId(invitationId)
                .action(action)
                .previousRole(previousRole)
                .newRole(newRole)
                .build());
    }

    private void addMemberIfMissing(Family family, User user, FamilyRole role) {
        if (familyMemberRepository.existsByFamilyIdAndUserId(family.getId(), user.getId())) {
            return;
        }

        FamilyMember member = FamilyMember.builder()
                .family(family)
                .user(user)
                .role(role)
                .build();
        try {
            familyMemberRepository.saveAndFlush(member);
        } catch (DataIntegrityViolationException ex) {
            throw new DuplicateResourceException("Thành viên đã tồn tại trong gia đình này");
        }
        provisionViewGrantsForFamily(user, family);
    }

    private void provisionViewGrantsForFamily(User owner, Family family) {
        List<HealthProfile> personalProfiles = healthProfileRepository.findByUserIdAndDeletedAtIsNull(owner.getId()).stream()
                .filter(profile -> profile.getFamily() == null && !Boolean.TRUE.equals(profile.getIsChild()))
                .toList();
        if (personalProfiles.isEmpty()) {
            return;
        }

        List<Long> profileIds = personalProfiles.stream()
                .map(HealthProfile::getId)
                .filter(Objects::nonNull)
                .toList();
        Map<Long, ProfilePrivacyGrant> existingGrants = profilePrivacyGrantRepository
                .findAllByFamilyIdAndProfileIdIn(family.getId(), profileIds)
                .stream()
                .collect(Collectors.toMap(
                        grant -> grant.getProfile().getId(),
                        grant -> grant,
                        (first, ignored) -> first
                ));

        List<ProfilePrivacyGrant> grants = personalProfiles.stream()
                .filter(profile -> profile.getId() != null)
                .map(profile -> {
                    ProfilePrivacyGrant grant = existingGrants.getOrDefault(profile.getId(), ProfilePrivacyGrant.builder()
                            .profile(profile)
                            .family(family)
                            .accessLevel(PrivacyAccessLevel.VIEW)
                            .build());
                    grant.setAccessLevel(PrivacyAccessLevel.VIEW);
                    grant.setRevokedAt(null);
                    return grant;
                })
                .toList();
        profilePrivacyGrantRepository.saveAll(grants);
    }

    private FamilyRole normalizeRole(FamilyRole role) {
        return role == null ? FamilyRole.MEMBER : role;
    }

    private FamilyRole normalizeJoinRole(FamilyRole role) {
        FamilyRole normalized = normalizeRole(role);
        if (normalized == FamilyRole.OWNER || normalized == FamilyRole.ADMIN) {
            return FamilyRole.MEMBER;
        }
        return normalized;
    }

    private String normalizeJoinCode(String joinCode) {
        if (joinCode == null || joinCode.isBlank()) {
            throw new BadRequestException("Mã gia đình không được để trống");
        }
        String normalized = joinCode.trim().replaceAll("\\s+", "").toUpperCase(Locale.ROOT);
        if (!JOIN_CODE_PATTERN.matcher(normalized).matches()) {
            throw new BadRequestException("Mã gia đình không hợp lệ");
        }
        return normalized;
    }

    private String requireFamilyName(String name) {
        if (name == null || name.trim().length() < MIN_FAMILY_NAME_LENGTH) {
            throw new BadRequestException("Tên gia đình phải từ " + MIN_FAMILY_NAME_LENGTH + " ký tự");
        }
        String normalized = name.trim();
        if (normalized.length() > MAX_FAMILY_NAME_LENGTH) {
            throw new BadRequestException("Tên gia đình không được vượt quá " + MAX_FAMILY_NAME_LENGTH + " ký tự");
        }
        return normalized;
    }

    private String requireInviteEmail(String email) {
        if (email == null || email.isBlank() || email.length() > MAX_INVITE_EMAIL_LENGTH
                || !EMAIL_PATTERN.matcher(email.trim()).matches()) {
            throw new BadRequestException("Email không hợp lệ");
        }
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private void ensureJoinCode(Family family) {
        if (family.getJoinCode() != null
                && family.getJoinCodeExpiresAt() != null
                && family.getJoinCodeExpiresAt().isAfter(Instant.now())) {
            return;
        }

        family.setJoinCode(generateUniqueJoinCode());
        family.setJoinCodeExpiresAt(Instant.now().plus(JOIN_CODE_TTL_DAYS, ChronoUnit.DAYS));
    }

    private String generateUniqueJoinCode() {
        familyRepository.acquireJoinCodeAllocationLock(JOIN_CODE_ADVISORY_LOCK_KEY);
        for (int attempt = 0; attempt < MAX_JOIN_CODE_GENERATION_ATTEMPTS; attempt++) {
            StringBuilder builder = new StringBuilder(JOIN_CODE_LENGTH);
            for (int i = 0; i < JOIN_CODE_LENGTH; i++) {
                builder.append(JOIN_CODE_ALPHABET.charAt(RANDOM.nextInt(JOIN_CODE_ALPHABET.length())));
            }
            String code = builder.toString();
            if (!familyRepository.existsByJoinCode(code)) {
                return code;
            }
        }
        throw new IllegalStateException("Không thể cấp mã gia đình duy nhất. Vui lòng thử lại.");
    }

    private FamilyJoinCodeResponse toJoinCodeResponse(Family family) {
        String joinCode = family.getJoinCode();
        String joinLink = "medicare://family/join?code=" + joinCode;
        return FamilyJoinCodeResponse.builder()
                .id(family.getId())
                .name(family.getName())
                .joinCode(joinCode)
                .joinLink(joinLink)
                .qrCodeBase64(generateQrCodeBase64(joinLink))
                .expiresAt(family.getJoinCodeExpiresAt())
                .build();
    }

    private String generateQrCodeBase64(String payload) {
        try {
            BitMatrix bitMatrix = new MultiFormatWriter().encode(payload, BarcodeFormat.QR_CODE, 256, 256);
            ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
            MatrixToImageWriter.writeToStream(bitMatrix, "PNG", outputStream);
            return Base64.getEncoder().encodeToString(outputStream.toByteArray());
        } catch (Exception e) {
            throw new BadRequestException("Không thể tạo mã QR gia đình");
        }
    }

    private String decodeQrPayload(MultipartFile image) {
        validateQrUploadSize(image);

        try {
            BufferedImage bufferedImage = ImageIO.read(image.getInputStream());
            if (bufferedImage == null) {
                throw new BadRequestException("Ảnh QR không hợp lệ");
            }
            if (bufferedImage.getWidth() > MAX_QR_IMAGE_DIMENSION
                    || bufferedImage.getHeight() > MAX_QR_IMAGE_DIMENSION) {
                throw new BadRequestException("Kích thước ảnh QR vượt quá giới hạn cho phép");
            }
            BinaryBitmap bitmap = new BinaryBitmap(
                    new HybridBinarizer(new BufferedImageLuminanceSource(bufferedImage)));
            return new MultiFormatReader().decode(bitmap).getText();
        } catch (BadRequestException e) {
            throw e;
        } catch (Exception e) {
            throw new BadRequestException("Không thể đọc mã QR gia đình");
        }
    }

    static void validateQrUploadSize(MultipartFile image) {
        if (image == null || image.isEmpty()) {
            throw new BadRequestException("Vui lòng tải lên ảnh QR");
        }
        if (image.getSize() > MAX_QR_IMAGE_BYTES) {
            throw new BadRequestException("Ảnh QR tải lên quá lớn");
        }
    }

    private String extractJoinCode(String payload) {
        if (payload == null || payload.isBlank()) {
            throw new BadRequestException("Mã QR không chứa mã gia đình");
        }

        String trimmed = payload.trim();
        try {
            URI uri = URI.create(trimmed);
            String query = uri.getRawQuery();
            if (query != null) {
                for (String pair : query.split("&")) {
                    String[] parts = pair.split("=", 2);
                    if (parts.length == 2 && "code".equalsIgnoreCase(parts[0])) {
                        return URLDecoder.decode(parts[1], StandardCharsets.UTF_8);
                    }
                }
            }
        } catch (IllegalArgumentException ignored) {
            // Raw join-code payloads are accepted below.
        }

        return trimmed;
    }

    private void notifyInvitationCreated(FamilyInvitation invitation) {
        if (invitation.getRecipient() == null) {
            return;
        }

        notificationService.createNotificationForUser(
                invitation.getRecipient(),
                "Bạn có lời mời gia đình mới",
                displayName(invitation.getSender()) + " đã mời bạn tham gia gia đình " + invitation.getFamily().getName() + ".",
                NotificationType.FAMILY,
                "FAMILY_INVITATION",
                invitation.getId()
        );
    }

    private void notifyInvitationHandled(FamilyInvitation invitation, User actor) {
        String action = invitation.getStatus() == InvitationStatus.ACCEPTED ? "chấp nhận" : "từ chối";
        notificationService.createNotificationForUser(
                invitation.getSender(),
                "Lời mời gia đình đã được " + action,
                displayName(actor) + " đã " + action + " lời mời tham gia gia đình " + invitation.getFamily().getName() + ".",
                NotificationType.FAMILY,
                "FAMILY_INVITATION",
                invitation.getId()
        );
    }

    private void notifyFamilyManagersMemberJoined(Family family, User newMember) {
        List<User> managers = familyMemberRepository.findAllByFamilyIdWithUser(family.getId()).stream()
                .filter(member -> member.getRole() == FamilyRole.OWNER || member.getRole() == FamilyRole.ADMIN)
                .map(FamilyMember::getUser)
                .filter(user -> !user.getId().equals(newMember.getId()))
                .toList();

        notificationService.createNotificationForUsers(
                managers,
                "Có thành viên mới trong gia đình",
                displayName(newMember) + " vừa tham gia gia đình " + family.getName() + ".",
                NotificationType.FAMILY,
                "FAMILY",
                family.getId()
        );
    }

    private void notifyOwnershipReceived(Family family, User actor, User newOwner) {
        notificationService.createNotificationForUser(
                newOwner,
                "Bạn đã trở thành chủ hộ",
                displayName(actor) + " đã chuyển quyền chủ hộ gia đình " + family.getName() + " cho bạn.",
                NotificationType.FAMILY,
                "FAMILY",
                family.getId()
        );
    }

    // The removed user can no longer open the family; the app routes FAMILY
    // notices to "Gia đình của tôi", which lists only families they still belong to.
    private void notifyMemberRemoved(Family family, User actor, User removedUser) {
        notificationService.createNotificationForUser(
                removedUser,
                "Bạn đã được đưa ra khỏi gia đình",
                displayName(actor) + " đã xóa bạn khỏi gia đình " + family.getName()
                        + ". Bạn không còn xem được hồ sơ trong gia đình này.",
                NotificationType.FAMILY,
                "FAMILY",
                family.getId()
        );
    }

    private String displayName(User user) {
        if (user.getFullName() != null && !user.getFullName().isBlank()) {
            return user.getFullName().trim();
        }
        return user.getEmail();
    }

    private FamilyInvitationResponse toInvitationResponse(FamilyInvitation invitation) {
        return FamilyInvitationResponse.builder()
                .inviteId(invitation.getId())
                .familyId(invitation.getFamily().getId())
                .name(invitation.getFamily().getName())
                .senderEmail(invitation.getSender().getEmail())
                .receiverEmail(invitation.getRecipientEmail())
                .role(invitation.getRole())
                .status(invitation.getStatus())
                .createdAt(invitation.getCreatedAt())
                .expiresAt(invitation.getExpiresAt())
                .build();
    }
}
