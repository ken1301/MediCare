package com.medicare.backend.features.community.service.impl;

import com.medicare.backend.core.api.PageResponse;
import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.core.exception.RateLimitExceededException;
import com.medicare.backend.core.exception.ResourceNotFoundException;
import com.medicare.backend.core.exception.UnauthorizedException;
import com.medicare.backend.core.ratelimit.RedisAtomicCounter;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.auth.repository.UserRepository;
import com.medicare.backend.features.community.dto.request.CreateArticleCommentRequest;
import com.medicare.backend.features.community.dto.request.CreateArticleRequest;
import com.medicare.backend.features.community.dto.request.CreateGroupCreationRequest;
import com.medicare.backend.features.community.dto.request.CreateGroupPostRequest;
import com.medicare.backend.features.community.dto.request.ReportPostRequest;
import com.medicare.backend.features.community.dto.request.UpdateGroupMemberRoleRequest;
import com.medicare.backend.features.community.dto.response.ArticleCommentResponse;
import com.medicare.backend.features.community.dto.response.ArticleLikeResponse;
import com.medicare.backend.features.community.dto.response.ArticleResponse;
import com.medicare.backend.features.community.dto.response.ChatGroupPreviewResponse;
import com.medicare.backend.features.community.dto.response.ChatGroupResponse;
import com.medicare.backend.features.community.dto.response.GroupCreationRequestResponse;
import com.medicare.backend.features.community.dto.response.GroupGovernanceAuditLogResponse;
import com.medicare.backend.features.community.dto.response.GroupMemberResponse;
import com.medicare.backend.features.community.dto.response.GroupPostResponse;
import com.medicare.backend.features.community.dto.response.GroupPostInteractionResponse;
import com.medicare.backend.features.community.dto.response.GroupPostCommentResponse;
import com.medicare.backend.features.community.dto.request.CreateGroupPostCommentRequest;
import com.medicare.backend.features.community.entity.Article;
import com.medicare.backend.features.community.entity.ArticleComment;
import com.medicare.backend.features.community.entity.ArticleLike;
import com.medicare.backend.features.community.entity.ChatGroup;
import com.medicare.backend.features.community.entity.GroupCreationAuditLog;
import com.medicare.backend.features.community.entity.GroupCreationRequest;
import com.medicare.backend.features.community.entity.GroupGovernanceAuditLog;
import com.medicare.backend.features.community.entity.GroupPost;
import com.medicare.backend.features.community.entity.GroupPostLike;
import com.medicare.backend.features.community.entity.GroupPostComment;
import com.medicare.backend.features.community.entity.ReportTicket;
import com.medicare.backend.features.community.entity.UserGroupMembership;
import com.medicare.backend.features.community.enums.GroupCreationAuditAction;
import com.medicare.backend.features.community.enums.GroupCreationRequestStatus;
import com.medicare.backend.features.community.enums.GroupGovernanceAuditAction;
import com.medicare.backend.features.community.enums.GroupRole;
import com.medicare.backend.features.community.enums.PostStatus;
import com.medicare.backend.features.community.enums.ReportStatus;
import com.medicare.backend.features.community.repository.ArticleCommentRepository;
import com.medicare.backend.features.community.repository.ArticleLikeRepository;
import com.medicare.backend.features.community.repository.ArticleRepository;
import com.medicare.backend.features.community.repository.ChatGroupRepository;
import com.medicare.backend.features.community.repository.GroupCreationAuditLogRepository;
import com.medicare.backend.features.community.repository.GroupCreationRequestRepository;
import com.medicare.backend.features.community.repository.GroupGovernanceAuditLogRepository;
import com.medicare.backend.features.community.repository.GroupPostRepository;
import com.medicare.backend.features.community.repository.GroupPostCountProjection;
import com.medicare.backend.features.community.repository.GroupPostLikeRepository;
import com.medicare.backend.features.community.repository.GroupPostCommentRepository;
import com.medicare.backend.features.community.repository.ReportTicketRepository;
import com.medicare.backend.features.community.repository.UserGroupMembershipRepository;
import com.medicare.backend.features.community.service.CommunityKnowledgeService;
import com.medicare.backend.features.doctorverification.entity.DoctorVerification;
import com.medicare.backend.features.doctorverification.enums.VerificationStatus;
import com.medicare.backend.features.doctorverification.repository.DoctorVerificationRepository;
import com.medicare.backend.features.doctorverification.service.DoctorCredentialPolicy;
import com.medicare.backend.features.notification.enums.NotificationType;
import com.medicare.backend.features.notification.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class CommunityKnowledgeServiceImpl implements CommunityKnowledgeService {

    private static final int MAX_REPORT_REASON_LENGTH = 500;
    private static final int MAX_GROUP_POST_TITLE_LENGTH = 500;
    private static final int MAX_GROUP_POST_CONTENT_LENGTH = 4000;
    private static final int MAX_GROUP_POST_TAGS_LENGTH = 500;
    private static final int MAX_GROUP_POST_IMAGE_URL_LENGTH = 1000;
    private static final int MAX_GROUP_POST_COMMENT_LENGTH = 2000;
    private static final int MAX_ARTICLE_TITLE_LENGTH = 200;
    private static final int MAX_ARTICLE_CONTENT_LENGTH = 20000;
    private static final int MAX_ARTICLE_TAGS_LENGTH = 500;
    private static final int MAX_ARTICLE_IMAGE_URL_LENGTH = 1000;
    private static final int MAX_ARTICLE_COMMENT_LENGTH = 2000;

    private static final Duration SLOW_MODE_WINDOW = Duration.ofSeconds(5);
    private static final int MAX_GOVERNANCE_AUDIT_LOGS = 200;

    private final ArticleRepository articleRepository;
    private final ArticleLikeRepository articleLikeRepository;
    private final ArticleCommentRepository articleCommentRepository;
    private final ChatGroupRepository chatGroupRepository;
    private final GroupCreationRequestRepository groupCreationRequestRepository;
    private final GroupCreationAuditLogRepository groupCreationAuditLogRepository;
    private final GroupGovernanceAuditLogRepository groupGovernanceAuditLogRepository;
    private final GroupPostRepository groupPostRepository;
    private final GroupPostLikeRepository groupPostLikeRepository;
    private final GroupPostCommentRepository groupPostCommentRepository;
    private final UserGroupMembershipRepository membershipRepository;
    private final ReportTicketRepository reportTicketRepository;
    private final UserRepository userRepository;
    private final DoctorVerificationRepository doctorVerificationRepository;
    private final DoctorCredentialPolicy doctorCredentialPolicy;
    private final RedisAtomicCounter redisAtomicCounter;
    private final NotificationService notificationService;

    @Override
    @Transactional(readOnly = true)
    public List<ArticleResponse> getArticles() {
        return mapArticles(articleRepository.findTop100ByOrderByCreatedAtDescIdDesc());
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ArticleResponse> getArticlesPage(Pageable pageable) {
        Page<Article> page = articleRepository.findAllByOrderByCreatedAtDescIdDesc(pageable);
        List<ArticleResponse> content = mapArticles(page.getContent());
        return PageResponse.<ArticleResponse>builder()
                .content(content)
                .page(page.getNumber())
                .size(page.getSize())
                .totalElements(page.getTotalElements())
                .totalPages(page.getTotalPages())
                .last(page.isLast())
                .build();
    }

    private List<ArticleResponse> mapArticles(List<Article> articles) {
        if (articles.isEmpty()) {
            return List.of();
        }

        Long currentUserId = getCurrentUserIdOrNull();
        List<Long> articleIds = articles.stream()
                .map(Article::getId)
                .filter(Objects::nonNull)
                .toList();

        Map<Long, Long> likeCounts = new HashMap<>();
        Map<Long, Long> commentCounts = new HashMap<>();
        Set<Long> likedArticleIds = new HashSet<>();

        if (!articleIds.isEmpty()) {
            articleLikeRepository.countByArticleIdIn(articleIds)
                    .forEach(summary -> likeCounts.put(summary.getArticleId(), safeCount(summary.getCount())));
            articleCommentRepository.countByArticleIdIn(articleIds)
                    .forEach(summary -> commentCounts.put(summary.getArticleId(), safeCount(summary.getCount())));
            if (currentUserId != null) {
                likedArticleIds.addAll(articleLikeRepository.findArticleIdsLikedByUser(articleIds, currentUserId));
            }
        }

        Set<Long> doctorAuthorIds = new HashSet<>();
        Set<Long> allAuthorIds = new HashSet<>();

        for (Article article : articles) {
            User author = article.getAuthor();
            if (author != null && author.getId() != null) {
                allAuthorIds.add(author.getId());
                if (author.getRole() == Role.DOCTOR) {
                    doctorAuthorIds.add(author.getId());
                }
            }
        }

        Map<Long, DoctorVerification> verificationMap = new HashMap<>();
        if (!doctorAuthorIds.isEmpty()) {
            List<DoctorVerification> verifications = doctorVerificationRepository.findAllByUserIdIn(doctorAuthorIds);
            for (DoctorVerification dv : verifications) {
                if (dv.getUser() != null && dv.getUser().getId() != null) {
                    verificationMap.put(dv.getUser().getId(), dv);
                }
            }
        }

        Map<Long, ChatGroup> privateGroupMap = new HashMap<>();
        if (!allAuthorIds.isEmpty()) {
            List<ChatGroup> privateGroups = chatGroupRepository.findByLeadDoctorIdInAndIsPrivateTrue(allAuthorIds);
            for (ChatGroup pg : privateGroups) {
                if (pg.getLeadDoctor() != null && pg.getLeadDoctor().getId() != null) {
                    privateGroupMap.put(pg.getLeadDoctor().getId(), pg);
                }
            }
        }

        Set<String> specialtiesToLookup = new HashSet<>();
        for (DoctorVerification dv : verificationMap.values()) {
            if (dv.getSpecialty() != null && !dv.getSpecialty().isBlank()) {
                specialtiesToLookup.add(dv.getSpecialty().trim().toLowerCase(Locale.ROOT));
            }
        }

        Map<String, ChatGroup> specialtyGroupMap = new HashMap<>();
        if (!specialtiesToLookup.isEmpty()) {
            List<ChatGroup> specialtyGroups = chatGroupRepository.findByIsPrivateFalseAndCategoryInIgnoreCase(specialtiesToLookup);
            for (ChatGroup sg : specialtyGroups) {
                if (sg.getCategory() != null && !sg.getCategory().isBlank()) {
                    specialtyGroupMap.putIfAbsent(sg.getCategory().trim().toLowerCase(Locale.ROOT), sg);
                }
            }
        }

        ArticleBatchMetadata metadata = new ArticleBatchMetadata(verificationMap, privateGroupMap, specialtyGroupMap);

        return articles.stream()
                .map(article -> {
                    Long articleId = article.getId();
                    ArticleInteractionStats stats = new ArticleInteractionStats(
                            likeCounts.getOrDefault(articleId, 0L),
                            commentCounts.getOrDefault(articleId, 0L),
                            articleId != null && likedArticleIds.contains(articleId)
                    );
                    return toArticleResponse(article, currentUserId, stats, metadata);
                })
                .toList();
    }


    @Override
    @Transactional
    public ArticleResponse createArticle(CreateArticleRequest request) {
        if (request == null) {
            throw new BadRequestException("Thông tin bài viết không được để trống");
        }
        String normalizedTitle = requireBoundedText(request.getTitle(), "Tiêu đề bài viết không được để trống",
                MAX_ARTICLE_TITLE_LENGTH, "Tiêu đề bài viết");
        String normalizedContent = requireBoundedText(request.getContent(), "Nội dung bài viết không được để trống",
                MAX_ARTICLE_CONTENT_LENGTH, "Nội dung bài viết");
        String normalizedTags = normalizeBoundedOptionalText(request.getTags(), MAX_ARTICLE_TAGS_LENGTH, "Thẻ");
        String normalizedImageUrl = normalizeBoundedOptionalText(request.getImageUrl(), MAX_ARTICLE_IMAGE_URL_LENGTH,
                "Đường dẫn ảnh");
        User currentUser = getCurrentUser();
        if (currentUser.getRole() == Role.DOCTOR) {
            ensureDoctorAccess(currentUser);
        } else if (currentUser.getRole() != Role.ADMIN) {
            throw new AccessDeniedException("Chỉ bác sĩ đủ điều kiện hoặc quản trị viên mới được đăng bài");
        }
        Article article = Article.builder()
                .title(normalizedTitle)
                .content(normalizedContent)
                .tags(normalizedTags)
                .imageUrl(normalizedImageUrl)
                .author(currentUser)
                .build();
        return toArticleResponse(articleRepository.save(article));
    }

    @Override
    @Transactional
    public ArticleLikeResponse toggleArticleLike(Long articleId) {
        requirePositiveId(articleId, "articleId");
        User currentUser = getCurrentUser();
        Article article = articleRepository.findByIdForUpdate(articleId)
                .orElseThrow(() -> new ResourceNotFoundException("Article", articleId));

        boolean likedByMe;
        var existing = articleLikeRepository.findByArticleIdAndUserId(articleId, currentUser.getId());
        if (existing.isPresent()) {
            articleLikeRepository.delete(existing.get());
            likedByMe = false;
        } else {
            articleLikeRepository.save(ArticleLike.builder()
                    .article(article)
                    .user(currentUser)
                    .build());
            likedByMe = true;
        }

        return ArticleLikeResponse.builder()
                .articleId(articleId)
                .likedByMe(likedByMe)
                .likeCount(articleLikeRepository.countByArticleId(articleId))
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ArticleCommentResponse> getArticleComments(Long articleId) {
        requirePositiveId(articleId, "articleId");
        if (!articleRepository.existsById(articleId)) {
            throw new ResourceNotFoundException("Article", articleId);
        }
        return articleCommentRepository.findTop100ByArticleIdOrderByCreatedAtAscIdAsc(articleId)
                .stream()
                .map(this::toArticleCommentResponse)
                .toList();
    }

    @Override
    @Transactional
    public ArticleCommentResponse createArticleComment(Long articleId, CreateArticleCommentRequest request) {
        if (request == null) {
            throw new BadRequestException("Thông tin bình luận không được để trống");
        }
        requirePositiveId(articleId, "articleId");
        String normalizedContent = requireBoundedText(request.getContent(), "Nội dung bình luận không được để trống",
                MAX_ARTICLE_COMMENT_LENGTH, "Nội dung bình luận");
        User currentUser = getCurrentUser();
        Article article = articleRepository.findById(articleId)
                .orElseThrow(() -> new ResourceNotFoundException("Article", articleId));

        ArticleComment comment = ArticleComment.builder()
                .article(article)
                .author(currentUser)
                .content(normalizedContent)
                .build();
        return toArticleCommentResponse(articleCommentRepository.save(comment));
    }

    @Override
    @Transactional(readOnly = true)
    public List<ChatGroupResponse> getChatGroups(String search, String category) {
        User currentUser = getCurrentUser();
        String keyword = normalizeOptionalText(search);
        String normalizedCategory = normalizeOptionalText(category);
        List<ChatGroup> candidateGroups = chatGroupRepository.searchGroups(keyword, normalizedCategory);
        if (candidateGroups.isEmpty()) {
            return List.of();
        }

        Set<Long> memberGroupIds = findMemberGroupIds(currentUser.getId(), candidateGroups);
        Map<Long, Long> memberCounts = findMemberCounts(candidateGroups);
        Map<Long, GroupPost> latestPosts = findLatestPosts(candidateGroups);
        return candidateGroups.stream()
                .filter(group -> !group.isPrivate()
                        || currentUser.getRole() == Role.ADMIN
                        || memberGroupIds.contains(group.getId()))
                .map(group -> toGroupResponse(group, currentUser.getId(), memberGroupIds.contains(group.getId()), memberCounts, latestPosts))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ChatGroupResponse> getMyChatGroups(String search) {
        User currentUser = getCurrentUser();
        String keyword = normalizeOptionalText(search);
        List<ChatGroup> groups = membershipRepository.findAllByUserIdWithGroupOrderByJoinedAtDesc(currentUser.getId())
                .stream()
                .map(UserGroupMembership::getGroup)
                .filter(group -> matchesGroupSearch(group, keyword))
                .toList();
        Map<Long, Long> memberCounts = findMemberCounts(groups);
        Map<Long, GroupPost> latestPosts = findLatestPosts(groups);
        return groups.stream()
                .map(group -> toGroupResponse(group, currentUser.getId(), true, memberCounts, latestPosts))
                .sorted(Comparator.comparing(
                        ChatGroupResponse::getLatestActivityAt,
                        Comparator.nullsLast(Comparator.reverseOrder())
                ))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ChatGroupResponse> getDiscoverChatGroups(String search) {
        User currentUser = getCurrentUser();
        String keyword = normalizeOptionalText(search);
        List<ChatGroup> publicGroups = chatGroupRepository.searchGroups(keyword, null)
                .stream()
                .filter(group -> !group.isPrivate())
                .toList();
        if (publicGroups.isEmpty()) {
            return List.of();
        }

        Set<Long> memberGroupIds = findMemberGroupIds(currentUser.getId(), publicGroups);
        Map<Long, Long> memberCounts = findMemberCounts(publicGroups);
        Map<Long, GroupPost> latestPosts = findLatestPosts(publicGroups);
        return publicGroups.stream()
                .filter(group -> !memberGroupIds.contains(group.getId()))
                .map(group -> toGroupResponse(group, currentUser.getId(), false, memberCounts, latestPosts))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ArticleCommentResponse> getArticleCommentsPage(Long articleId, Pageable pageable) {
        requirePositiveId(articleId, "articleId");
        if (!articleRepository.existsById(articleId)) {
            throw new ResourceNotFoundException("Article", articleId);
        }
        Page<ArticleCommentResponse> page = articleCommentRepository
                .findPageByArticleIdOrderByCreatedAtAsc(articleId, pageable)
                .map(this::toArticleCommentResponse);
        return PageResponse.of(page);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ChatGroupResponse> getChatGroupsPage(String search, String category, Pageable pageable) {
        User currentUser = getCurrentUser();
        Page<ChatGroup> page = chatGroupRepository.searchVisibleGroups(
                normalizeOptionalText(search),
                normalizeOptionalText(category),
                currentUser.getId(),
                currentUser.getRole() == Role.ADMIN,
                pageable
        );
        return toChatGroupPage(page, currentUser.getId(), false);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ChatGroupResponse> getMyChatGroupsPage(String search, Pageable pageable) {
        User currentUser = getCurrentUser();
        Page<ChatGroup> page = membershipRepository
                .searchByUserId(currentUser.getId(), normalizeOptionalText(search), pageable)
                .map(UserGroupMembership::getGroup);
        return toChatGroupPage(page, currentUser.getId(), true);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ChatGroupResponse> getDiscoverChatGroupsPage(String search, Pageable pageable) {
        User currentUser = getCurrentUser();
        Page<ChatGroup> page = chatGroupRepository.searchDiscoverableGroups(
                normalizeOptionalText(search),
                currentUser.getId(),
                pageable
        );
        return toChatGroupPage(page, currentUser.getId(), false);
    }

    @Override
    @Transactional
    public GroupCreationRequestResponse createGroupRequest(CreateGroupCreationRequest request) {
        if (request == null) {
            throw new BadRequestException("Thông tin yêu cầu tạo nhóm không được để trống");
        }
        String normalizedName = requireBoundedText(request.getName(), "Tên nhóm không được để trống",
                120, "Tên nhóm");
        String normalizedShortDescription = requireBoundedText(request.getShortDescription(),
                "Mô tả ngắn không được để trống", 255, "Mô tả ngắn");
        String normalizedCategory = requireBoundedText(request.getCategory(), "Chuyên khoa không được để trống",
                80, "Chuyên khoa");
        String normalizedGroupType = requireBoundedText(request.getGroupType(), "Loại nhóm không được để trống",
                40, "Loại nhóm");
        String normalizedCoverImageUrl = normalizeBoundedOptionalText(request.getCoverImageUrl(), 1000,
                "Đường dẫn ảnh bìa");
        String normalizedModerationIntent = normalizeBoundedOptionalText(request.getModerationIntent(), 120,
                "Mục đích kiểm duyệt");
        User currentUser = getCurrentUser();
        ensureEligibleDoctorCanCreateGroup(currentUser);

        if (groupCreationRequestRepository.existsByRequesterIdAndStatus(
                currentUser.getId(),
                GroupCreationRequestStatus.PENDING
        )) {
            throw new BadRequestException("Bạn đã có một yêu cầu tạo nhóm đang chờ duyệt");
        }

        if (chatGroupRepository.existsByNameIgnoreCase(normalizedName)
                || groupCreationRequestRepository.existsByNameIgnoreCaseAndStatus(normalizedName, GroupCreationRequestStatus.PENDING)) {
            throw new BadRequestException("Tên nhóm đã tồn tại hoặc đang chờ duyệt");
        }

        if (isDoctorClinicType(normalizedGroupType)
                && chatGroupRepository.findByLeadDoctorIdAndIsPrivateTrue(currentUser.getId()).isPresent()) {
            throw new BadRequestException("Bác sĩ này đã có một phòng khám số đang hoạt động");
        }

        GroupCreationRequest groupRequest = groupCreationRequestRepository.save(GroupCreationRequest.builder()
                .requester(currentUser)
                .groupType(normalizedGroupType)
                .name(normalizedName)
                .shortDescription(normalizedShortDescription)
                .detailedPurpose(requireNormalizedText(request.getDetailedPurpose(), "Mục đích chi tiết không được để trống"))
                .category(normalizedCategory)
                .coverImageUrl(normalizedCoverImageUrl)
                .moderationIntent(normalizedModerationIntent)
                .communityRules(normalizeOptionalText(request.getCommunityRules()))
                .status(GroupCreationRequestStatus.PENDING)
                .build());

        saveGroupCreationAudit(groupRequest, currentUser, GroupCreationAuditAction.SUBMITTED, null);
        return toGroupCreationRequestResponse(groupRequest);
    }

    @Override
    @Transactional(readOnly = true)
    public List<GroupCreationRequestResponse> getMyGroupRequests() {
        User currentUser = getCurrentUser();
        ensureDoctorAccess(currentUser);
        return groupCreationRequestRepository.findTop100ByRequesterIdOrderByCreatedAtDescIdDesc(currentUser.getId())
                .stream()
                .map(this::toGroupCreationRequestResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<GroupCreationRequestResponse> getMyGroupRequestsPage(Pageable pageable) {
        User currentUser = getCurrentUser();
        ensureDoctorAccess(currentUser);
        return PageResponse.of(groupCreationRequestRepository
                .findPageByRequesterIdOrderByCreatedAtDesc(currentUser.getId(), pageable)
                .map(this::toGroupCreationRequestResponse));
    }

    @Override
    @Transactional(readOnly = true)
    public List<GroupCreationRequestResponse> getAdminGroupRequests() {
        ensureAdminAccess(getCurrentUser());
        return groupCreationRequestRepository.findTop100ByOrderByCreatedAtDescIdDesc()
                .stream()
                .map(this::toGroupCreationRequestResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<GroupCreationRequestResponse> getAdminGroupRequestsPage(
            Pageable pageable, GroupCreationRequestStatus status) {
        ensureAdminAccess(getCurrentUser());
        var requests = status == null
                ? groupCreationRequestRepository.findPageOrderByCreatedAtDesc(pageable)
                : groupCreationRequestRepository.findByStatusOrderByCreatedAtDescIdDesc(status, pageable);
        return PageResponse.of(requests.map(this::toGroupCreationRequestResponse));
    }

    @Override
    @Transactional
    public void approveGroupRequest(Long requestId) {
        requirePositiveId(requestId, "requestId");
        User currentUser = getCurrentUser();
        ensureAdminAccess(currentUser);

        GroupCreationRequest groupRequest = groupCreationRequestRepository.findById(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("GroupCreationRequest", requestId));
        ensurePendingGroupRequest(groupRequest);

        if (chatGroupRepository.existsByNameIgnoreCase(groupRequest.getName())) {
            throw new BadRequestException("Tên nhóm đã tồn tại trong hệ thống");
        }
        if (isDoctorClinicType(groupRequest.getGroupType())
                && chatGroupRepository.findByLeadDoctorIdAndIsPrivateTrue(groupRequest.getRequester().getId()).isPresent()) {
            throw new BadRequestException("Bác sĩ yêu cầu đã có một phòng khám số đang hoạt động");
        }

        ChatGroup chatGroup = chatGroupRepository.save(ChatGroup.builder()
                .name(groupRequest.getName())
                .description(groupRequest.getShortDescription())
                .category(groupRequest.getCategory())
                .tags(groupRequest.getModerationIntent())
                .isPrivate(isDoctorClinicType(groupRequest.getGroupType()))
                .leadDoctor(groupRequest.getRequester())
                .build());

        membershipRepository.findByGroupIdAndUserId(chatGroup.getId(), groupRequest.getRequester().getId())
                .orElseGet(() -> membershipRepository.save(UserGroupMembership.builder()
                        .group(chatGroup)
                        .user(groupRequest.getRequester())
                        .groupRole(GroupRole.HOST)
                        .build()));

        groupRequest.setStatus(GroupCreationRequestStatus.APPROVED);
        groupRequest.setReviewer(currentUser);
        groupRequest.setReviewedAt(Instant.now());
        groupRequest.setRejectionReason(null);
        groupCreationRequestRepository.save(groupRequest);
        saveGroupCreationAudit(groupRequest, currentUser, GroupCreationAuditAction.APPROVED, null);
    }

    @Override
    @Transactional
    public void rejectGroupRequest(Long requestId, String reason) {
        requirePositiveId(requestId, "requestId");
        User currentUser = getCurrentUser();
        ensureAdminAccess(currentUser);

        String normalizedReason = requireNormalizedText(reason, "Lý do từ chối không được để trống");
        GroupCreationRequest groupRequest = groupCreationRequestRepository.findById(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("GroupCreationRequest", requestId));
        ensurePendingGroupRequest(groupRequest);

        groupRequest.setStatus(GroupCreationRequestStatus.REJECTED);
        groupRequest.setReviewer(currentUser);
        groupRequest.setReviewedAt(Instant.now());
        groupRequest.setRejectionReason(normalizedReason);
        groupCreationRequestRepository.save(groupRequest);
        saveGroupCreationAudit(groupRequest, currentUser, GroupCreationAuditAction.REJECTED, normalizedReason);
    }

    @Override
    @Transactional(readOnly = true)
    public ChatGroupPreviewResponse getChatGroupPreview(Long groupId) {
        User currentUser = getCurrentUser();
        ChatGroup group = getChatGroupOrThrow(groupId);
        ensureCanPreviewGroup(group, currentUser);
        return toGroupPreviewResponse(group, currentUser);
    }

    @Override
    @Transactional
    public ChatGroupPreviewResponse joinChatGroup(Long groupId) {
        User currentUser = getCurrentUser();
        ChatGroup group = getChatGroupForUpdate(groupId);
        ensureCanJoinGroup(group, currentUser);
        ensureGroupWritable(group, "tham gia");

        membershipRepository.findByGroupIdAndUserId(groupId, currentUser.getId())
                .orElseGet(() -> membershipRepository.save(UserGroupMembership.builder()
                        .group(group)
                        .user(currentUser)
                        .groupRole(isLeadDoctor(group, currentUser) ? GroupRole.HOST : GroupRole.MEMBER)
                        .build()));

        return toGroupPreviewResponse(group, currentUser);
    }

    @Override
    @Transactional
    public void leaveChatGroup(Long groupId) {
        User currentUser = getCurrentUser();
        getChatGroupForUpdate(groupId);
        UserGroupMembership membership = membershipRepository.findByGroupIdAndUserId(groupId, currentUser.getId())
                .orElseThrow(() -> new ResourceNotFoundException("UserGroupMembership", "groupId", groupId.toString()));

        if (membership.getGroupRole() == GroupRole.HOST) {
            if (membershipRepository.countByGroupIdAndGroupRole(groupId, GroupRole.HOST) <= 1) {
                throw new BadRequestException("Nhom phai luon co it nhat mot host");
            }
            if (currentUser.getRole() != Role.ADMIN) {
                throw new BadRequestException("Host không thể rời phòng tư vấn đang quản lý");
            }
        }

        membershipRepository.delete(membership);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<GroupPostResponse> getGroupPosts(Long groupId, Pageable pageable) {
        User currentUser = getCurrentUser();
        getChatGroupOrThrow(groupId);
        ensureCanEnterGroup(groupId, currentUser);

        Page<GroupPost> page = groupPostRepository
                .findAllByChatGroupIdAndStatusOrderByCreatedAtDesc(groupId, PostStatus.APPROVED, pageable)
                ;
        return toGroupPostPage(page, currentUser.getId());
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<GroupPostResponse> getMyGroupPosts(Long groupId, Pageable pageable) {
        User currentUser = getCurrentUser();
        getChatGroupOrThrow(groupId);
        ensureCanEnterGroup(groupId, currentUser);

        Page<GroupPost> page = groupPostRepository
                .findAllByChatGroupIdAndAuthorIdOrderByCreatedAtDesc(groupId, currentUser.getId(), pageable)
                ;
        return toGroupPostPage(page, currentUser.getId());
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<GroupPostResponse> getPendingGroupPosts(Long groupId, Pageable pageable) {
        User currentUser = getCurrentUser();
        ChatGroup group = getChatGroupOrThrow(groupId);
        ensureCanModerate(group, currentUser);

        Page<GroupPost> page = groupPostRepository
                .findAllByChatGroupIdAndStatusOrderByCreatedAtDesc(groupId, PostStatus.PENDING_APPROVAL, pageable)
                ;
        return toGroupPostPage(page, currentUser.getId());
    }

    private PageResponse<GroupPostResponse> toGroupPostPage(Page<GroupPost> page, Long currentUserId) {
        List<Long> postIds = page.getContent().stream()
                .map(GroupPost::getId)
                .filter(id -> id != null)
                .toList();

        Map<Long, Long> likeCounts = new HashMap<>();
        Map<Long, Long> commentCounts = new HashMap<>();
        Set<Long> likedPostIds = new HashSet<>();
        if (!postIds.isEmpty()) {
            groupPostLikeRepository.countByGroupPostIdIn(postIds)
                    .forEach(summary -> likeCounts.put(summary.getPostId(), safeCount(summary.getCount())));
            groupPostCommentRepository.countByGroupPostIdIn(postIds)
                    .forEach(summary -> commentCounts.put(summary.getPostId(), safeCount(summary.getCount())));
            if (currentUserId != null) {
                likedPostIds.addAll(groupPostLikeRepository.findGroupPostIdsLikedByUser(postIds, currentUserId));
            }
        }

        Page<GroupPostResponse> responsePage = page.map(post -> {
            Long postId = post.getId();
            return toPostResponse(post, currentUserId, new PostInteractionStats(
                    likeCounts.getOrDefault(postId, 0L),
                    commentCounts.getOrDefault(postId, 0L),
                    postId != null && likedPostIds.contains(postId)
            ));
        });
        return PageResponse.of(responsePage);
    }

    private long safeCount(Long count) {
        return count != null ? count : 0L;
    }

    @Override
    @Transactional
    public void approveGroupPost(Long postId) {
        requirePositiveId(postId, "postId");
        User currentUser = getCurrentUser();
        GroupPost post = groupPostRepository.findByIdForUpdate(postId)
                .orElseThrow(() -> new ResourceNotFoundException("GroupPost", postId));
        
        ensureCanModerate(post.getChatGroup(), currentUser);
        ensurePendingGroupPost(post);
        
        post.setStatus(PostStatus.APPROVED);
        post.setRejectionReason(null);
        post.setReviewer(currentUser);
        groupPostRepository.save(post);

        if (post.getAuthor() != null) {
            notificationService.createNotificationForUser(
                    post.getAuthor(),
                    "Bài viết đã được phê duyệt",
                    "Bài viết của bạn trong nhóm đã được phê duyệt",
                    NotificationType.SYSTEM,
                    "GROUP_POST",
                    post.getChatGroup().getId()
            );
        }
    }

    @Override
    @Transactional
    public void rejectGroupPost(Long postId, String reason) {
        requirePositiveId(postId, "postId");
        String normalizedReason = requireNormalizedText(reason, "Lý do từ chối không được để trống");
        User currentUser = getCurrentUser();
        GroupPost post = groupPostRepository.findByIdForUpdate(postId)
                .orElseThrow(() -> new ResourceNotFoundException("GroupPost", postId));
        
        ensureCanModerate(post.getChatGroup(), currentUser);
        ensurePendingGroupPost(post);
        
        post.setStatus(PostStatus.REJECTED);
        post.setRejectionReason(normalizedReason);
        post.setReviewer(currentUser);
        groupPostRepository.save(post);

        if (post.getAuthor() != null) {
            notificationService.createNotificationForUser(
                    post.getAuthor(),
                    "Bài viết bị từ chối",
                    "Bài viết của bạn trong nhóm bị từ chối. Lý do: " + normalizedReason,
                    NotificationType.SYSTEM,
                    "GROUP_POST",
                    post.getChatGroup().getId()
            );
        }
    }

    @Override
    @Transactional
    public GroupPostResponse createGroupPost(Long groupId, CreateGroupPostRequest request) {
        if (request == null) {
            throw new BadRequestException("Thông tin bài viết không được để trống");
        }
        String trimmedTitle = requireTrimmedTitle(request);
        String trimmedContent = requireTrimmedContent(request);
        String normalizedTags = normalizeBoundedOptionalText(request.getTags(), MAX_GROUP_POST_TAGS_LENGTH,
                "Tags");
        String normalizedImageUrl = normalizeBoundedOptionalText(request.getImageUrl(), MAX_GROUP_POST_IMAGE_URL_LENGTH,
                "Đường dẫn ảnh");
        User currentUser = getCurrentUser();
        ChatGroup chatGroup = getChatGroupForUpdate(groupId);
        ensureCanEnterGroup(groupId, currentUser);
        ensureGroupWritable(chatGroup, "dang bai");
        enforceSlowMode(groupId, currentUser);

        GroupPost replyToPost = resolveReplyToPost(chatGroup.getId(), request.getReplyToPostId());

        GroupPost post = GroupPost.builder()
                .chatGroup(chatGroup)
                .author(currentUser)
                .replyToPost(replyToPost)
                .title(trimmedTitle)
                .content(trimmedContent)
                .tags(normalizedTags)
                .imageUrl(normalizedImageUrl)
                .status(PostStatus.PENDING_APPROVAL)
                .build();
        return toPostResponse(groupPostRepository.save(post), currentUser.getId());
    }

    @Override
    @Transactional
    public GroupPostResponse updateGroupPost(Long postId, CreateGroupPostRequest request) {
        if (request == null) {
            throw new BadRequestException("Thông tin bài viết không được để trống");
        }
        requirePositiveId(postId, "postId");
        String trimmedTitle = requireTrimmedTitle(request);
        String trimmedContent = requireTrimmedContent(request);
        String normalizedTags = normalizeBoundedOptionalText(request.getTags(), MAX_GROUP_POST_TAGS_LENGTH,
                "Tags");
        String normalizedImageUrl = normalizeBoundedOptionalText(request.getImageUrl(), MAX_GROUP_POST_IMAGE_URL_LENGTH,
                "Đường dẫn ảnh");
        User currentUser = getCurrentUser();
        GroupPost post = groupPostRepository.findByIdForUpdate(postId)
                .orElseThrow(() -> new ResourceNotFoundException("GroupPost", postId));

        ensureAuthorOwnsPost(post, currentUser);
        ensureCanEnterGroup(post.getChatGroup().getId(), currentUser);
        ensureGroupWritable(post.getChatGroup(), "cap nhat bai viet");
        enforceSlowMode(post.getChatGroup().getId(), currentUser);

        post.setTitle(trimmedTitle);
        post.setContent(trimmedContent);
        post.setTags(normalizedTags);
        post.setImageUrl(normalizedImageUrl);
        if (postId.equals(request.getReplyToPostId())) {
            throw new BadRequestException("Bài viết không thể trả lời chính nó");
        }
        post.setReplyToPost(resolveReplyToPost(post.getChatGroup().getId(), request.getReplyToPostId()));
        post.setStatus(PostStatus.PENDING_APPROVAL);
        post.setRejectionReason(null);
        post.setReviewer(null);

        return toPostResponse(groupPostRepository.save(post), currentUser.getId());
    }

    @Override
    @Transactional
    public void deleteGroupPost(Long postId) {
        requirePositiveId(postId, "postId");
        User currentUser = getCurrentUser();
        GroupPost post = groupPostRepository.findByIdForUpdate(postId)
                .orElseThrow(() -> new ResourceNotFoundException("GroupPost", postId));

        ensureCanDeletePost(post, currentUser);
        if (post.getAuthor() != null
                && post.getAuthor().getId().equals(currentUser.getId())
                && reportTicketRepository.existsByReportedPostIdAndStatus(postId, ReportStatus.PENDING)) {
            throw new BadRequestException("Bài viết đang có báo cáo chờ xử lý và chưa thể tự xóa");
        }
        cleanupPostDependencies(postId, currentUser);
        groupPostRepository.delete(post);
    }

    @Override
    @Transactional
    public void reportPost(Long postId, ReportPostRequest request) {
        if (request == null) {
            throw new BadRequestException("Thông tin báo cáo không được để trống");
        }
        String normalizedReason = requireNormalizedText(request.getReason(), "Lý do báo cáo không được để trống");
        if (normalizedReason.length() > MAX_REPORT_REASON_LENGTH) {
            throw new BadRequestException("Lý do báo cáo không được vượt quá 500 ký tự");
        }
        requirePositiveId(postId, "postId");
        User currentUser = getCurrentUser();
        GroupPost post = groupPostRepository.findByIdForUpdate(postId)
                .orElseThrow(() -> new ResourceNotFoundException("GroupPost", postId));
        ChatGroup group = post.getChatGroup();
        if (group == null) {
            throw new ResourceNotFoundException("ChatGroup", "postId", postId.toString());
        }
        if (post.getStatus() != PostStatus.APPROVED) {
            throw new BadRequestException("Chỉ có thể báo cáo bài viết đã được duyệt");
        }
        ensureCanEnterGroup(group.getId(), currentUser);
        if (reportTicketRepository.existsByReporterIdAndReportedPostIdAndStatus(
                currentUser.getId(), postId, ReportStatus.PENDING)) {
            throw new BadRequestException("Bạn đã báo cáo bài viết này");
        }

        reportTicketRepository.save(ReportTicket.builder()
                .reportedPost(post)
                .reporter(currentUser)
                .reason(normalizedReason)
                .build());
    }

    @Override
    @Transactional
    public void reportComment(Long commentId, ReportPostRequest request) {
        if (request == null) {
            throw new BadRequestException("Thông tin báo cáo không được để trống");
        }
        String normalizedReason = requireNormalizedText(request.getReason(), "Lý do báo cáo không được để trống");
        if (normalizedReason.length() > MAX_REPORT_REASON_LENGTH) {
            throw new BadRequestException("Lý do báo cáo không được vượt quá 500 ký tự");
        }
        requirePositiveId(commentId, "commentId");
        User currentUser = getCurrentUser();
        GroupPostComment comment = groupPostCommentRepository.findByIdForUpdate(commentId)
                .orElseThrow(() -> new ResourceNotFoundException("GroupPostComment", commentId));
        if (comment.getDeletedAt() != null) {
            throw new BadRequestException("Không thể báo cáo bình luận đã bị gỡ");
        }

        GroupPost post = comment.getGroupPost();
        if (post == null || post.getChatGroup() == null) {
            throw new ResourceNotFoundException("GroupPost", "commentId", commentId.toString());
        }
        if (post.getStatus() != PostStatus.APPROVED) {
            throw new BadRequestException("Chỉ có thể báo cáo bình luận trên bài viết đã được duyệt");
        }
        ensureCanEnterGroup(post.getChatGroup().getId(), currentUser);
        if (reportTicketRepository.existsByReporterIdAndReportedCommentIdAndStatus(
                currentUser.getId(), commentId, ReportStatus.PENDING)) {
            throw new BadRequestException("Bạn đã báo cáo bình luận này");
        }

        reportTicketRepository.save(ReportTicket.builder()
                .reportedComment(comment)
                .reporter(currentUser)
                .reason(normalizedReason)
                .build());
    }

    @Transactional(readOnly = true)
    public List<GroupMemberResponse> getGroupMembers(Long groupId) {
        User currentUser = getCurrentUser();
        getChatGroupOrThrow(groupId);
        ensureCanEnterGroup(groupId, currentUser);

        return membershipRepository.findTop100ByGroupIdOrderByGroupRoleDescJoinedAtAscIdAsc(groupId)
                .stream()
                .map(membership -> toGroupMemberResponse(membership, currentUser))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<GroupMemberResponse> getGroupMembersPage(Long groupId, String search, Pageable pageable) {
        User currentUser = getCurrentUser();
        getChatGroupOrThrow(groupId);
        ensureCanEnterGroup(groupId, currentUser);

        Page<UserGroupMembership> page = membershipRepository.searchMembersByGroupId(
                groupId,
                normalizeOptionalText(search),
                pageable
        );
        return PageResponse.of(page.map(membership -> toGroupMemberResponse(membership, currentUser)));
    }

    @Override
    @Transactional(readOnly = true)
    public List<GroupGovernanceAuditLogResponse> getGroupGovernanceAuditLogs(Long groupId) {
        ensureCanViewGovernanceAuditLogs(groupId);
        return groupGovernanceAuditLogRepository.findRecentByGroupIdWithUsers(
                        groupId,
                        PageRequest.of(0, MAX_GOVERNANCE_AUDIT_LOGS)
                )
                .stream()
                .map(this::toGovernanceAuditLogResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<GroupGovernanceAuditLogResponse> getGroupGovernanceAuditLogsPage(
            Long groupId,
            Pageable pageable
    ) {
        ensureCanViewGovernanceAuditLogs(groupId);
        return PageResponse.of(groupGovernanceAuditLogRepository
                .findPageByGroupIdWithUsers(groupId, pageable)
                .map(this::toGovernanceAuditLogResponse));
    }

    private void ensureCanViewGovernanceAuditLogs(Long groupId) {
        User currentUser = getCurrentUser();
        ChatGroup group = getChatGroupOrThrow(groupId);
        boolean isSystemAdmin = currentUser.getRole() == Role.ADMIN;
        boolean isHostOfThisGroup = membershipRepository.existsByGroupIdAndUserIdAndGroupRole(
                group.getId(),
                currentUser.getId(),
                GroupRole.HOST
        );
        if (!isSystemAdmin && !isHostOfThisGroup) {
            throw new AccessDeniedException("Bạn không có quyền xem nhật ký quản trị của nhóm này");
        }
    }

    private GroupGovernanceAuditLogResponse toGovernanceAuditLogResponse(GroupGovernanceAuditLog log) {
        return GroupGovernanceAuditLogResponse.builder()
                .id(log.getId())
                .action(log.getAction() != null ? log.getAction().name() : null)
                .actorId(log.getActor() != null ? log.getActor().getId() : null)
                .actorName(log.getActor() != null ? log.getActor().getFullName() : null)
                .targetUserId(log.getTargetUser() != null ? log.getTargetUser().getId() : null)
                .targetUserName(log.getTargetUser() != null ? log.getTargetUser().getFullName() : null)
                .previousRole(log.getPreviousRole() != null ? log.getPreviousRole().name() : null)
                .newRole(log.getNewRole() != null ? log.getNewRole().name() : null)
                .note(log.getNote())
                .createdAt(log.getCreatedAt())
                .build();
    }

    @Override
    @Transactional
    public GroupMemberResponse updateGroupMemberRole(Long groupId, Long targetUserId, UpdateGroupMemberRoleRequest request) {
        if (request == null) {
            throw new BadRequestException("Thông tin thay đổi vai trò không được để trống");
        }
        requirePositiveId(groupId, "groupId");
        requirePositiveId(targetUserId, "targetUserId");
        User currentUser = getCurrentUser();
        ChatGroup group = getChatGroupForUpdate(groupId);
        ensureCanManageGroupMembers(group, currentUser);
        String normalizedReason = requireNormalizedText(request.getReason(), "Lý do thay đổi vai trò không được để trống");

        UserGroupMembership targetMembership = membershipRepository.findByGroupIdAndUserId(groupId, targetUserId)
                .orElseThrow(() -> new ResourceNotFoundException("UserGroupMembership", "targetUserId", targetUserId.toString()));
        GroupRole previousRole = targetMembership.getGroupRole();
        GroupRole targetRole = parseGroupRole(request.getRole());
        boolean isSystemAdmin = currentUser.getRole() == Role.ADMIN;

        if (currentUser.getId().equals(targetUserId) && targetMembership.getGroupRole() == GroupRole.HOST && targetRole != GroupRole.HOST) {
            throw new BadRequestException("Host không thể tự hạ quyền của chính mình");
        }
        if ((targetMembership.getGroupRole() == GroupRole.HOST || targetRole == GroupRole.HOST) && !isSystemAdmin) {
            throw new AccessDeniedException("Chỉ Admin hệ thống mới có quyền thay đổi vai trò Host");
        }

        if (previousRole == GroupRole.HOST && targetRole != GroupRole.HOST
                && membershipRepository.countByGroupIdAndGroupRole(groupId, GroupRole.HOST) <= 1) {
            throw new BadRequestException("Nhom phai luon co it nhat mot host");
        }

        targetMembership.setGroupRole(targetRole);
        UserGroupMembership savedMembership = membershipRepository.save(targetMembership);
        if (previousRole != targetRole) {
            saveGovernanceAudit(
                    group,
                    currentUser,
                    targetMembership.getUser(),
                    isSystemAdmin ? GroupGovernanceAuditAction.ADMIN_ROLE_OVERRIDE : GroupGovernanceAuditAction.ROLE_UPDATED,
                    previousRole,
                    targetRole,
                    normalizedReason
            );
        }
        return toGroupMemberResponse(savedMembership, currentUser);
    }

    @Override
    @Transactional
    public void kickMember(Long groupId, Long targetUserId, String reason) {
        requirePositiveId(groupId, "groupId");
        requirePositiveId(targetUserId, "targetUserId");
        User currentUser = getCurrentUser();
        ChatGroup group = getChatGroupForUpdate(groupId);
        String normalizedReason = requireNormalizedText(reason, "Lý do mời thành viên rời nhóm không được để trống");
        UserGroupMembership targetMembership = membershipRepository.findByGroupIdAndUserId(groupId, targetUserId)
                .orElseThrow(() -> new ResourceNotFoundException("UserGroupMembership", "targetUserId", targetUserId.toString()));

        boolean isSystemAdmin = currentUser.getRole() == Role.ADMIN;
        boolean isHostOfThisGroup = membershipRepository.existsByGroupIdAndUserIdAndGroupRole(
                group.getId(),
                currentUser.getId(),
                GroupRole.HOST
        );

        if (!isSystemAdmin && !isHostOfThisGroup) {
            throw new AccessDeniedException("Bạn không có quyền mời thành viên ra khỏi nhóm này");
        }

        if (currentUser.getId().equals(targetUserId)) {
            throw new BadRequestException("Bạn không thể tự mời chính mình ra khỏi nhóm");
        }

        if (targetMembership.getGroupRole() == GroupRole.HOST && !isSystemAdmin) {
            throw new AccessDeniedException("Chỉ Admin hệ thống mới có quyền gỡ Host khỏi nhóm");
        }

        if (targetMembership.getGroupRole() == GroupRole.HOST
                && membershipRepository.countByGroupIdAndGroupRole(groupId, GroupRole.HOST) <= 1) {
            throw new BadRequestException("Nhom phai luon co it nhat mot host");
        }

        membershipRepository.delete(targetMembership);
        saveGovernanceAudit(
                group,
                currentUser,
                targetMembership.getUser(),
                isSystemAdmin ? GroupGovernanceAuditAction.ADMIN_MEMBER_REMOVED : GroupGovernanceAuditAction.MEMBER_REMOVED,
                targetMembership.getGroupRole(),
                null,
                normalizedReason
        );
    }

    @Override
    @Transactional
    public void freezeGroup(Long groupId, String reason) {
        User currentUser = getCurrentUser();
        ensureAdminAccess(currentUser);
        String normalizedReason = requireNormalizedText(reason, "Lý do tạm khóa nhóm không được để trống");
        ChatGroup group = getChatGroupForUpdate(groupId);
        if (!group.isFrozen()) {
            group.setFrozen(true);
            chatGroupRepository.save(group);
            saveGovernanceAudit(group, currentUser, null, GroupGovernanceAuditAction.GROUP_FROZEN, null, null, normalizedReason);
        }
    }

    @Override
    @Transactional
    public void unfreezeGroup(Long groupId, String reason) {
        User currentUser = getCurrentUser();
        ensureAdminAccess(currentUser);
        String normalizedReason = requireNormalizedText(reason, "Lý do mở lại nhóm không được để trống");
        ChatGroup group = getChatGroupForUpdate(groupId);
        if (group.isFrozen()) {
            group.setFrozen(false);
            chatGroupRepository.save(group);
            saveGovernanceAudit(group, currentUser, null, GroupGovernanceAuditAction.GROUP_UNFROZEN, null, null, normalizedReason);
        }
    }

    @Override
    @Transactional
    public GroupPostInteractionResponse toggleGroupPostLike(Long postId) {
        requirePositiveId(postId, "postId");
        User currentUser = getCurrentUser();
        GroupPost post = groupPostRepository.findByIdForUpdate(postId)
                .orElseThrow(() -> new ResourceNotFoundException("GroupPost", postId));
        
        if (post.getStatus() != PostStatus.APPROVED) {
            throw new BadRequestException("Chỉ có thể tương tác với bài viết đã được duyệt");
        }
        ensureCanEnterGroup(post.getChatGroup().getId(), currentUser);

        boolean likedByMe;
        var existing = groupPostLikeRepository.findByGroupPostIdAndUserId(postId, currentUser.getId());
        if (existing.isPresent()) {
            groupPostLikeRepository.delete(existing.get());
            likedByMe = false;
        } else {
            groupPostLikeRepository.save(GroupPostLike.builder()
                    .groupPost(post)
                    .user(currentUser)
                    .build());
            likedByMe = true;
        }

        return GroupPostInteractionResponse.builder()
                .postId(postId)
                .likedByMe(likedByMe)
                .likeCount(groupPostLikeRepository.countByGroupPostId(postId))
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<GroupPostCommentResponse> getGroupPostComments(Long postId, Pageable pageable) {
        requirePositiveId(postId, "postId");
        User currentUser = getCurrentUser();
        GroupPost post = groupPostRepository.findById(postId)
                .orElseThrow(() -> new ResourceNotFoundException("GroupPost", postId));
        
        if (post.getStatus() != PostStatus.APPROVED) {
            throw new BadRequestException("Chỉ có thể xem bình luận của bài viết đã được duyệt");
        }
        ensureCanEnterGroup(post.getChatGroup().getId(), currentUser);

        Page<GroupPostCommentResponse> page = groupPostCommentRepository
                .findByGroupPostIdOrderByCreatedAtDesc(postId, pageable)
                .map(this::toGroupPostCommentResponse);
        return PageResponse.of(page);
    }

    @Override
    @Transactional
    public GroupPostCommentResponse createGroupPostComment(Long postId, CreateGroupPostCommentRequest request) {
        if (request == null) {
            throw new BadRequestException("Thông tin bình luận không được để trống");
        }
        requirePositiveId(postId, "postId");
        String trimmedContent = normalizeBoundedOptionalText(request.getContent(), MAX_GROUP_POST_COMMENT_LENGTH,
                "Nội dung bình luận");
        if (trimmedContent == null) {
            throw new BadRequestException("Nội dung bình luận không được để trống");
        }
        User currentUser = getCurrentUser();
        GroupPost post = groupPostRepository.findByIdForUpdate(postId)
                .orElseThrow(() -> new ResourceNotFoundException("GroupPost", postId));

        ChatGroup group = getChatGroupForUpdate(post.getChatGroup().getId());
        if (post.getStatus() != PostStatus.APPROVED) {
            throw new BadRequestException("Chỉ có thể bình luận trên bài viết đã được duyệt");
        }
        ensureCanEnterGroup(group.getId(), currentUser);
        ensureGroupWritable(group, "binh luan");
        enforceSlowMode(group.getId(), currentUser);
        GroupPostComment comment = GroupPostComment.builder()
                .groupPost(post)
                .author(currentUser)
                .content(trimmedContent)
                .build();

        return toGroupPostCommentResponse(groupPostCommentRepository.save(comment));
    }

    private GroupPostCommentResponse toGroupPostCommentResponse(GroupPostComment comment) {
        User author = comment.getAuthor();
        GroupPost post = comment.getGroupPost();
        return GroupPostCommentResponse.builder()
                .id(comment.getId())
                .groupPostId(post != null ? post.getId() : null)
                .authorId(author != null ? author.getId() : null)
                .authorName(author != null ? author.getFullName() : null)
                .authorAvatarUrl(author != null ? author.getAvatarUrl() : null)
                .authorRole(author != null && author.getRole() != null ? author.getRole().name() : null)
                .content(comment.getContent())
                .createdAt(comment.getCreatedAt())
                .build();
    }

    private void enforceSlowMode(Long groupId, User currentUser) {
        if (currentUser.getRole() == null || currentUser.getRole() == Role.DOCTOR || currentUser.getRole() == Role.ADMIN) {
            return;
        }

        String key = "community:slowmode:group:" + groupId + ":user:" + currentUser.getId();
        long count = redisAtomicCounter.increment(key, SLOW_MODE_WINDOW);
        if (count > 1) {
            throw new RateLimitExceededException("Vui lòng đợi 5 giây trước khi thực hiện thao tác tiếp theo");
        }
    }

    private ChatGroup getChatGroupOrThrow(Long groupId) {
        requirePositiveId(groupId, "groupId");
        return chatGroupRepository.findById(groupId)
                .orElseThrow(() -> new ResourceNotFoundException("ChatGroup", groupId));
    }

    private ChatGroup getChatGroupForUpdate(Long groupId) {
        requirePositiveId(groupId, "groupId");
        return chatGroupRepository.findByIdForUpdate(groupId)
                .orElseThrow(() -> new ResourceNotFoundException("ChatGroup", groupId));
    }

    private void ensureCanEnterGroup(Long groupId, User user) {
        boolean isMember = membershipRepository.existsByGroupIdAndUserId(groupId, user.getId());
        if (!isMember && user.getRole() != Role.ADMIN) {
            throw new AccessDeniedException("Bạn phải tham gia nhóm trước khi xem hoặc gửi bài viết");
        }
    }

    private Set<Long> findMemberGroupIds(Long userId, List<ChatGroup> groups) {
        List<Long> groupIds = groups.stream()
                .map(ChatGroup::getId)
                .filter(Objects::nonNull)
                .toList();
        if (groupIds.isEmpty()) {
            return Set.of();
        }
        return new HashSet<>(membershipRepository.findGroupIdsByUserIdAndGroupIdIn(userId, groupIds));
    }
    private boolean canDiscoverGroup(ChatGroup group, User user) {
        if (!group.isPrivate()) {
            return true;
        }
        return user.getRole() == Role.ADMIN
                || membershipRepository.existsByGroupIdAndUserId(group.getId(), user.getId());
    }

    private void ensureCanPreviewGroup(ChatGroup group, User user) {
        if (!canDiscoverGroup(group, user)) {
            throw new AccessDeniedException("Bạn không có quyền xem nhóm riêng tư này");
        }
    }

    private void ensureCanJoinGroup(ChatGroup group, User user) {
        if (!group.isPrivate() || user.getRole() == Role.ADMIN || isLeadDoctor(group, user)) {
            return;
        }
        throw new AccessDeniedException("Nhóm riêng tư chỉ dành cho thành viên được mời");
    }

    private void ensurePendingGroupPost(GroupPost post) {
        if (post.getStatus() != PostStatus.PENDING_APPROVAL) {
            throw new BadRequestException("Bài viết không ở trạng thái chờ duyệt");
        }
    }

    private void ensureGroupWritable(ChatGroup group, String actionLabel) {
        if (group.isFrozen()) {
            throw new BadRequestException("Nhom dang tam khoa, khong the " + actionLabel);
        }
    }

    private void ensureAuthorOwnsPost(GroupPost post, User user) {
        if (post.getAuthor() == null || !post.getAuthor().getId().equals(user.getId())) {
            throw new AccessDeniedException("Bạn chỉ có thể chỉnh sửa hoặc xóa bài viết của mình");
        }
    }

    private void ensureCanDeletePost(GroupPost post, User user) {
        if (post.getAuthor() != null && post.getAuthor().getId().equals(user.getId())) {
            ensureCanEnterGroup(post.getChatGroup().getId(), user);
            return;
        }
        ensureCanModerate(post.getChatGroup(), user);
    }

    private String requireTrimmedTitle(CreateGroupPostRequest request) {
        String title = normalizeBoundedOptionalText(request != null ? request.getTitle() : null,
                MAX_GROUP_POST_TITLE_LENGTH, "Tiêu đề");
        if (title == null) {
            throw new BadRequestException("Tiêu đề không được để trống");
        }
        return title;
    }

    private String requireTrimmedContent(CreateGroupPostRequest request) {
        String content = normalizeBoundedOptionalText(request != null ? request.getContent() : null,
                MAX_GROUP_POST_CONTENT_LENGTH, "Nội dung");
        if (content == null) {
            throw new BadRequestException("Nội dung không được để trống");
        }
        return content;
    }

    private String normalizeBoundedOptionalText(String value, int maxLength, String fieldLabel) {
        String normalized = normalizeOptionalText(value);
        if (normalized != null && normalized.length() > maxLength) {
            throw new BadRequestException(fieldLabel + " không được vượt quá " + maxLength + " ký tự");
        }
        return normalized;
    }

    private GroupPost resolveReplyToPost(Long groupId, Long replyToPostId) {
        if (replyToPostId == null) {
            return null;
        }
        GroupPost replyToPost = groupPostRepository.findById(replyToPostId)
                .orElseThrow(() -> new ResourceNotFoundException("GroupPost", replyToPostId));
        if (replyToPost.getChatGroup() == null || !replyToPost.getChatGroup().getId().equals(groupId)) {
            throw new BadRequestException("Bài viết trả lời không thuộc nhóm này");
        }
        if (replyToPost.getStatus() != PostStatus.APPROVED) {
            throw new BadRequestException("Chỉ có thể trả lời bài viết đã được duyệt");
        }
        return replyToPost;
    }

    private void cleanupPostDependencies(Long postId, User resolvedBy) {
        reportTicketRepository.findAllByReportedPostId(postId).forEach(report -> {
            report.setStatus(ReportStatus.RESOLVED);
            report.setResolvedBy(resolvedBy);
            report.setResolvedAt(Instant.now());
            report.setReportedPost(null);
            reportTicketRepository.save(report);
        });
        groupPostRepository.clearRepliesByPostId(postId);
        groupPostLikeRepository.deleteAllByGroupPostId(postId);
        List<GroupPostComment> comments = groupPostCommentRepository.findAllByGroupPostId(postId);
        List<Long> commentIds = comments.stream()
                .map(GroupPostComment::getId)
                .filter(java.util.Objects::nonNull)
                .toList();
        Map<Long, List<ReportTicket>> reportsByCommentId = commentIds.isEmpty()
                ? Map.of()
                : reportTicketRepository.findAllByReportedCommentIdIn(commentIds).stream()
                .filter(report -> report.getReportedComment() != null
                        && report.getReportedComment().getId() != null)
                .collect(java.util.stream.Collectors.groupingBy(report -> report.getReportedComment().getId()));
        for (GroupPostComment comment : comments) {
            for (ReportTicket report : reportsByCommentId.getOrDefault(comment.getId(), List.of())) {
                if (report.getStatus() == ReportStatus.PENDING) {
                    report.setStatus(ReportStatus.RESOLVED);
                    report.setResolvedBy(resolvedBy);
                    report.setResolvedAt(Instant.now());
                }
                report.setReportedComment(null);
                reportTicketRepository.save(report);
            }
        }
        groupPostCommentRepository.deleteAllByGroupPostId(postId);
    }

    private void ensureCanModerate(ChatGroup group, User currentUser) {
        if (currentUser.getRole() == Role.ADMIN) {
            return;
        }
        UserGroupMembership membership = membershipRepository.findByGroupIdAndUserId(group.getId(), currentUser.getId())
                .orElse(null);
        boolean canModerate = membership != null
                && (membership.getGroupRole() == GroupRole.HOST || membership.getGroupRole() == GroupRole.MODERATOR);
        if (!canModerate) {
            throw new AccessDeniedException("Chỉ Quản trị viên, Host và Moderator mới có quyền duyệt bài viết");
        }
    }

    private void ensureCanManageGroupMembers(ChatGroup group, User currentUser) {
        if (currentUser.getRole() == Role.ADMIN) {
            return;
        }
        boolean isHost = membershipRepository.existsByGroupIdAndUserIdAndGroupRole(
                group.getId(),
                currentUser.getId(),
                GroupRole.HOST
        );
        if (!isHost) {
            throw new AccessDeniedException("Chỉ Admin hệ thống và Host mới có quyền quản lý thành viên nhóm");
        }
    }

    private GroupRole parseGroupRole(String rawRole) {
        String normalized = rawRole == null ? "" : rawRole.trim().toUpperCase(Locale.ROOT);
        try {
            return GroupRole.valueOf(normalized);
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("Vai trò nhóm không hợp lệ");
        }
    }

    private GroupMemberResponse toGroupMemberResponse(UserGroupMembership membership) {
        return toGroupMemberResponse(membership, null);
    }

    private GroupMemberResponse toGroupMemberResponse(UserGroupMembership membership, User currentUser) {
        User user = membership.getUser();
        boolean canSeeEmail = user != null && currentUser != null && (
                currentUser.getRole() == Role.ADMIN ||
                (user.getId() != null && user.getId().equals(currentUser.getId()))
        );
        return GroupMemberResponse.builder()
                .userId(user != null ? user.getId() : null)
                .fullName(user != null ? user.getFullName() : null)
                .email(canSeeEmail ? user.getEmail() : null)
                .avatarUrl(user != null ? user.getAvatarUrl() : null)
                .role(membership.getGroupRole())
                .active(user != null && Boolean.TRUE.equals(user.getIsActive()))
                .joinedAt(membership.getJoinedAt())
                .build();
    }

    private void ensureEligibleDoctorCanCreateGroup(User currentUser) {
        if (currentUser.getRole() != Role.DOCTOR) {
            throw new AccessDeniedException("Chỉ tài khoản bác sĩ mới được gửi yêu cầu tạo nhóm");
        }
        if (!Boolean.TRUE.equals(currentUser.getIsActive())) {
            throw new BadRequestException("Tài khoản bác sĩ đang bị khóa");
        }
        if (!doctorCredentialPolicy.isEligibleDoctor(currentUser)) {
            throw new AccessDeniedException("Hồ sơ bác sĩ chưa được duyệt hoặc không còn hiệu lực");
        }
    }

    private void ensureDoctorAccess(User currentUser) {
        if (currentUser.getRole() != Role.DOCTOR) {
            throw new AccessDeniedException("Chi bac si moi co the truy cap tinh nang nay");
        }
        if (!Boolean.TRUE.equals(currentUser.getIsActive())) {
            throw new BadRequestException("Tai khoan bac si da bi khoa");
        }
        if (!doctorCredentialPolicy.isEligibleDoctor(currentUser)) {
            throw new AccessDeniedException("Bác sĩ không còn quyền truy cập do hồ sơ chứng chỉ chưa hợp lệ");
        }
    }

    private void ensureAdminAccess(User currentUser) {
        if (currentUser.getRole() != Role.ADMIN) {
            throw new AccessDeniedException("Chỉ quản trị viên hệ thống mới có quyền xử lý yêu cầu nhóm");
        }
    }

    private void saveGovernanceAudit(
            ChatGroup group,
            User actor,
            User targetUser,
            GroupGovernanceAuditAction action,
            GroupRole previousRole,
            GroupRole newRole,
            String note
    ) {
        groupGovernanceAuditLogRepository.save(GroupGovernanceAuditLog.builder()
                .group(group)
                .actor(actor)
                .targetUser(targetUser)
                .action(action)
                .previousRole(previousRole)
                .newRole(newRole)
                .note(note)
                .build());
    }

    private void ensurePendingGroupRequest(GroupCreationRequest groupRequest) {
        if (groupRequest.getStatus() != GroupCreationRequestStatus.PENDING) {
            throw new BadRequestException("Yêu cầu tạo nhóm này đã được xử lý");
        }
    }

    private void saveGroupCreationAudit(
            GroupCreationRequest groupRequest,
            User actor,
            GroupCreationAuditAction action,
            String note
    ) {
        groupCreationAuditLogRepository.save(GroupCreationAuditLog.builder()
                .groupCreationRequest(groupRequest)
                .actor(actor)
                .action(action)
                .note(normalizeOptionalText(note))
                .build());
    }

    private String normalizeGroupType(String rawType) {
        String normalized = requireNormalizedText(rawType, "Loại nhóm không được để trống").toUpperCase(Locale.ROOT);
        if (!normalized.equals("SPECIALTY_PUBLIC") && !normalized.equals("DOCTOR_CLINIC")) {
            throw new BadRequestException("Loại nhóm không hợp lệ");
        }
        return normalized;
    }

    private boolean isDoctorClinicType(String groupType) {
        return "DOCTOR_CLINIC".equals(normalizeGroupType(groupType));
    }

    private String requireNormalizedText(String value, String message) {
        String normalized = normalizeOptionalText(value);
        if (normalized == null) {
            throw new BadRequestException(message);
        }
        return normalized;
    }

    private String requireBoundedText(String value, String requiredMessage, int maxLength, String fieldLabel) {
        String normalized = requireNormalizedText(value, requiredMessage);
        if (normalized.length() > maxLength) {
            throw new BadRequestException(fieldLabel + " không được vượt quá " + maxLength + " ký tự");
        }
        return normalized;
    }

    private Long requirePositiveId(Long id, String fieldName) {
        if (id == null || id <= 0) {
            throw new BadRequestException(fieldName + " không hợp lệ");
        }
        return id;
    }

    private boolean isLeadDoctor(ChatGroup group, User user) {
        return group.getLeadDoctor() != null && group.getLeadDoctor().getId().equals(user.getId());
    }

    private String normalizeOptionalText(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private ArticleResponse toArticleResponse(Article article) {
        Long currentUserId = getCurrentUserIdOrNull();
        return toArticleResponse(article, currentUserId, loadArticleInteractionStats(article.getId(), currentUserId));
    }

    private ArticleInteractionStats loadArticleInteractionStats(Long articleId, Long currentUserId) {
        return new ArticleInteractionStats(
                articleLikeRepository.countByArticleId(articleId),
                articleCommentRepository.countByArticleId(articleId),
                currentUserId != null && articleLikeRepository.existsByArticleIdAndUserId(articleId, currentUserId)
        );
    }

    private ArticleResponse toArticleResponse(Article article, Long currentUserId, ArticleInteractionStats stats) {
        User author = article.getAuthor();
        DoctorVerification verification = author != null && author.getRole() == Role.DOCTOR
                ? doctorVerificationRepository.findByUserId(author.getId()).orElse(null)
                : null;
        String specialty = verification != null ? verification.getSpecialty() : null;
        ChatGroup privateGroup = author != null
                ? chatGroupRepository.findByLeadDoctorIdAndIsPrivateTrue(author.getId()).orElse(null)
                : null;
        ChatGroup specialtyGroup = specialty != null
                ? chatGroupRepository.findFirstByCategoryIgnoreCaseAndIsPrivateFalse(specialty).orElse(null)
                : null;
        return ArticleResponse.builder()
                .id(article.getId())
                .title(article.getTitle())
                .content(article.getContent())
                .tags(article.getTags())
                .imageUrl(article.getImageUrl())
                .authorId(author != null ? author.getId() : null)
                .authorName(author != null ? author.getFullName() : null)
                .authorAvatarUrl(author != null ? author.getAvatarUrl() : null)
                .authorRole(author != null && author.getRole() != null ? author.getRole().name() : null)
                .authorSpecialty(specialty)
                .authorHospitalName(verification != null ? verification.getHospitalName() : null)
                .authorPrivateGroupId(privateGroup != null ? privateGroup.getId() : null)
                .authorSpecialtyGroupId(specialtyGroup != null ? specialtyGroup.getId() : null)
                .createdAt(article.getCreatedAt())
                .likeCount(stats.likeCount())
                .commentCount(stats.commentCount())
                .likedByMe(stats.likedByMe())
                .build();
    }

    private ArticleResponse toArticleResponse(
            Article article,
            Long currentUserId,
            ArticleInteractionStats stats,
            ArticleBatchMetadata metadata
    ) {
        User author = article.getAuthor();
        DoctorVerification verification = author != null && author.getRole() == Role.DOCTOR && author.getId() != null
                ? metadata.getVerification(author.getId())
                : null;
        String specialty = verification != null ? verification.getSpecialty() : null;
        ChatGroup privateGroup = author != null && author.getId() != null
                ? metadata.getPrivateGroup(author.getId())
                : null;
        ChatGroup specialtyGroup = metadata.getSpecialtyGroup(specialty);

        return ArticleResponse.builder()
                .id(article.getId())
                .title(article.getTitle())
                .content(article.getContent())
                .tags(article.getTags())
                .imageUrl(article.getImageUrl())
                .authorId(author != null ? author.getId() : null)
                .authorName(author != null ? author.getFullName() : null)
                .authorAvatarUrl(author != null ? author.getAvatarUrl() : null)
                .authorRole(author != null && author.getRole() != null ? author.getRole().name() : null)
                .authorSpecialty(specialty)
                .authorHospitalName(verification != null ? verification.getHospitalName() : null)
                .authorPrivateGroupId(privateGroup != null ? privateGroup.getId() : null)
                .authorSpecialtyGroupId(specialtyGroup != null ? specialtyGroup.getId() : null)
                .createdAt(article.getCreatedAt())
                .likeCount(stats.likeCount())
                .commentCount(stats.commentCount())
                .likedByMe(stats.likedByMe())
                .build();
    }

    private record ArticleBatchMetadata(
            Map<Long, DoctorVerification> verificationMap,
            Map<Long, ChatGroup> privateGroupMap,
            Map<String, ChatGroup> specialtyGroupMap
    ) {
        public DoctorVerification getVerification(Long userId) {
            return userId != null ? verificationMap.get(userId) : null;
        }

        public ChatGroup getPrivateGroup(Long userId) {
            return userId != null ? privateGroupMap.get(userId) : null;
        }

        public ChatGroup getSpecialtyGroup(String specialty) {
            if (specialty == null || specialty.isBlank()) {
                return null;
            }
            return specialtyGroupMap.get(specialty.trim().toLowerCase(Locale.ROOT));
        }
    }

    private record ArticleInteractionStats(long likeCount, long commentCount, boolean likedByMe) {
    }


    private Long getCurrentUserIdOrNull() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return null;
        }
        String email = authentication.getName();
        if (email == null || "anonymousUser".equals(email)) {
            return null;
        }
        return userRepository.findByEmail(email)
                .map(User::getId)
                .orElse(null);
    }

    private User getCurrentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new UnauthorizedException("Vui lòng đăng nhập");
        }
        Object principal = authentication.getPrincipal();
        if (principal instanceof User user) {
            return user;
        }
        String email = authentication.getName();
        if (email == null || "anonymousUser".equals(email)) {
            throw new UnauthorizedException("Vui lòng đăng nhập");
        }
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new UnauthorizedException("Vui lòng đăng nhập"));
    }

    private ArticleCommentResponse toArticleCommentResponse(ArticleComment comment) {
        User author = comment.getAuthor();
        Article article = comment.getArticle();
        return ArticleCommentResponse.builder()
                .id(comment.getId())
                .articleId(article != null ? article.getId() : null)
                .authorId(author != null ? author.getId() : null)
                .authorName(author != null ? author.getFullName() : null)
                .authorRole(author != null && author.getRole() != null ? author.getRole().name() : null)
                .content(comment.getContent())
                .createdAt(comment.getCreatedAt())
                .build();
    }

    private boolean matchesGroupSearch(ChatGroup group, String keyword) {
        if (keyword == null) {
            return true;
        }
        String normalized = keyword.toLowerCase(Locale.ROOT);
        return containsIgnoreCase(group.getName(), normalized)
                || containsIgnoreCase(group.getDescription(), normalized)
                || containsIgnoreCase(group.getCategory(), normalized)
                || containsIgnoreCase(group.getTags(), normalized)
                || (group.getLeadDoctor() != null && containsIgnoreCase(group.getLeadDoctor().getFullName(), normalized));
    }

    private boolean containsIgnoreCase(String value, String normalizedKeyword) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(normalizedKeyword);
    }

    private ChatGroupResponse toGroupResponse(
            ChatGroup group,
            Long currentUserId,
            Boolean joinedOverride,
            Map<Long, Long> memberCounts,
            Map<Long, GroupPost> latestPosts
    ) {
        User leadDoctor = group.getLeadDoctor();
        GroupPost latestPost = latestPosts.get(group.getId());
        return ChatGroupResponse.builder()
                .id(group.getId())
                .name(group.getName())
                .description(group.getDescription())
                .category(group.getCategory())
                .tags(group.getTags())
                .isPrivate(group.isPrivate())
                .leadDoctorId(leadDoctor != null ? leadDoctor.getId() : null)
                .leadDoctorName(leadDoctor != null ? leadDoctor.getFullName() : null)
                .memberCount(memberCounts.getOrDefault(group.getId(), 0L))
                .joined(joinedOverride != null
                        ? joinedOverride
                        : currentUserId != null && membershipRepository.existsByGroupIdAndUserId(group.getId(), currentUserId))
                .isFrozen(group.isFrozen())
                .latestMessage(latestPost != null ? latestPost.getContent() : "Nhóm vừa được tạo")
                .latestActivityAt(latestPost != null ? latestPost.getCreatedAt() : group.getCreatedAt())
                .build();
    }

    private ChatGroupResponse toGroupResponse(ChatGroup group, Long currentUserId) {
        return toGroupResponse(group, currentUserId, null);
    }

    private ChatGroupResponse toGroupResponse(ChatGroup group, Long currentUserId, Boolean joinedOverride) {
        User leadDoctor = group.getLeadDoctor();
        GroupPost latestPost = groupPostRepository.findFirstByChatGroupIdAndStatusOrderByCreatedAtDescIdDesc(group.getId(), PostStatus.APPROVED).orElse(null);
        return ChatGroupResponse.builder()
                .id(group.getId())
                .name(group.getName())
                .description(group.getDescription())
                .category(group.getCategory())
                .tags(group.getTags())
                .isPrivate(group.isPrivate())
                .leadDoctorId(leadDoctor != null ? leadDoctor.getId() : null)
                .leadDoctorName(leadDoctor != null ? leadDoctor.getFullName() : null)
                .memberCount(membershipRepository.countByGroupId(group.getId()))
                .joined(joinedOverride != null
                        ? joinedOverride
                        : currentUserId != null && membershipRepository.existsByGroupIdAndUserId(group.getId(), currentUserId))
                .isFrozen(group.isFrozen())
                .latestMessage(latestPost != null ? latestPost.getContent() : "Nhóm vừa được tạo")
                .latestActivityAt(latestPost != null ? latestPost.getCreatedAt() : group.getCreatedAt())
                .build();
    }

    private PageResponse<ChatGroupResponse> toChatGroupPage(
            Page<ChatGroup> page,
            Long currentUserId,
            boolean joinedForEveryGroup
    ) {
        List<ChatGroup> groups = page.getContent();
        Set<Long> memberGroupIds = findMemberGroupIds(currentUserId, groups);
        Map<Long, Long> memberCounts = findMemberCounts(groups);
        Map<Long, GroupPost> latestPosts = findLatestPosts(groups);

        Page<ChatGroupResponse> responsePage = page.map(group -> toGroupResponse(
                group,
                currentUserId,
                joinedForEveryGroup || memberGroupIds.contains(group.getId()),
                memberCounts,
                latestPosts
        ));
        return PageResponse.of(responsePage);
    }

    private Map<Long, Long> findMemberCounts(List<ChatGroup> groups) {
        List<Long> groupIds = groups.stream().map(ChatGroup::getId).toList();
        if (groupIds.isEmpty()) {
            return Map.of();
        }
        return membershipRepository.countByGroupIdIn(groupIds).stream()
                .collect(java.util.stream.Collectors.toMap(
                        UserGroupMembershipRepository.GroupMemberCountProjection::getGroupId,
                        UserGroupMembershipRepository.GroupMemberCountProjection::getMemberCount
                ));
    }

    private Map<Long, GroupPost> findLatestPosts(List<ChatGroup> groups) {
        List<Long> groupIds = groups.stream().map(ChatGroup::getId).toList();
        if (groupIds.isEmpty()) {
            return Map.of();
        }
        return groupPostRepository.findLatestByChatGroupIdIn(groupIds, PostStatus.APPROVED).stream()
                .collect(java.util.stream.Collectors.toMap(
                        post -> post.getChatGroup().getId(),
                        post -> post,
                        (first, ignored) -> first
                ));
    }

    private ChatGroupPreviewResponse toGroupPreviewResponse(ChatGroup group, User currentUser) {
        User leadDoctor = group.getLeadDoctor();
        var membership = membershipRepository.findByGroupIdAndUserId(group.getId(), currentUser.getId()).orElse(null);
        return ChatGroupPreviewResponse.builder()
                .id(group.getId())
                .name(group.getName())
                .description(group.getDescription())
                .category(group.getCategory())
                .tags(group.getTags())
                .isPrivate(group.isPrivate())
                .leadDoctorId(leadDoctor != null ? leadDoctor.getId() : null)
                .leadDoctorName(leadDoctor != null ? leadDoctor.getFullName() : null)
                .memberCount(membershipRepository.countByGroupId(group.getId()))
                .joined(membership != null || currentUser.getRole() == Role.ADMIN)
                .myRole(membership != null ? membership.getGroupRole() : null)
                .isFrozen(group.isFrozen())
                .rules("Trao đổi văn minh, không tự ý chẩn đoán hoặc thay thế chỉ định của bác sĩ. Khi có dấu hiệu nguy hiểm, hãy liên hệ cơ sở y tế gần nhất.")
                .build();
    }

    private GroupPostResponse toPostResponse(GroupPost post, Long currentUserId) {
        return toPostResponse(post, currentUserId, loadPostInteractionStats(post.getId(), currentUserId));
    }

    private PostInteractionStats loadPostInteractionStats(Long postId, Long currentUserId) {
        return new PostInteractionStats(
                groupPostLikeRepository.countByGroupPostId(postId),
                groupPostCommentRepository.countByGroupPostIdAndDeletedAtIsNull(postId),
                currentUserId != null && groupPostLikeRepository.existsByGroupPostIdAndUserId(postId, currentUserId)
        );
    }

    private GroupPostResponse toPostResponse(
            GroupPost post,
            Long currentUserId,
            PostInteractionStats stats) {
        User author = post.getAuthor();
        ChatGroup group = post.getChatGroup();

        return GroupPostResponse.builder()
                .id(post.getId())
                .chatGroupId(group != null ? group.getId() : null)
                .chatGroupName(group != null ? group.getName() : null)
                .authorId(author != null ? author.getId() : null)
                .authorName(author != null ? author.getFullName() : null)
                .authorAvatarUrl(author != null ? author.getAvatarUrl() : null)
                .authorRole(author != null && author.getRole() != null ? author.getRole().name() : null)
                .title(post.getTitle())
                .content(post.getContent())
                .tags(post.getTags())
                .replyToPostId(post.getReplyToPost() != null ? post.getReplyToPost().getId() : null)
                .imageUrl(post.getImageUrl())
                .createdAt(post.getCreatedAt())
                .status(post.getStatus())
                .rejectionReason(post.getRejectionReason())
                .likeCount(stats.likeCount())
                .commentCount(stats.commentCount())
                .likedByMe(stats.likedByMe())
                .build();
    }

    private record PostInteractionStats(long likeCount, long commentCount, boolean likedByMe) {
    }

    private GroupCreationRequestResponse toGroupCreationRequestResponse(GroupCreationRequest groupRequest) {
        return GroupCreationRequestResponse.builder()
                .id(groupRequest.getId())
                .requesterId(groupRequest.getRequester() != null ? groupRequest.getRequester().getId() : null)
                .groupType(groupRequest.getGroupType())
                .name(groupRequest.getName())
                .shortDescription(groupRequest.getShortDescription())
                .detailedPurpose(groupRequest.getDetailedPurpose())
                .category(groupRequest.getCategory())
                .coverImageUrl(groupRequest.getCoverImageUrl())
                .status(groupRequest.getStatus() != null ? groupRequest.getStatus().name() : null)
                .rejectionReason(groupRequest.getRejectionReason())
                .reviewerId(groupRequest.getReviewer() != null ? groupRequest.getReviewer().getId() : null)
                .reviewedAt(groupRequest.getReviewedAt())
                .createdAt(groupRequest.getCreatedAt())
                .build();
    }

}
