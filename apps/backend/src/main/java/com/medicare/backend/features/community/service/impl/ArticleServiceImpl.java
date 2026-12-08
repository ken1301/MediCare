package com.medicare.backend.features.community.service.impl;

import com.medicare.backend.core.api.PageResponse;
import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.core.exception.ResourceNotFoundException;
import com.medicare.backend.core.exception.UnauthorizedException;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.auth.repository.UserRepository;
import com.medicare.backend.features.community.dto.request.CreateArticleCommentRequest;
import com.medicare.backend.features.community.dto.request.CreateArticleRequest;
import com.medicare.backend.features.community.dto.request.ReportPostRequest;
import com.medicare.backend.features.community.dto.response.ArticleAuthorCardResponse;
import com.medicare.backend.features.community.dto.response.ArticleCommentResponse;
import com.medicare.backend.features.community.dto.response.ArticleLikeResponse;
import com.medicare.backend.features.community.dto.response.ArticleResponse;
import com.medicare.backend.features.community.dto.response.CommentLikeResponse;
import com.medicare.backend.features.community.entity.Article;
import com.medicare.backend.features.community.entity.ArticleComment;
import com.medicare.backend.features.community.entity.ArticleCommentLike;
import com.medicare.backend.features.community.entity.ArticleImage;
import com.medicare.backend.features.community.entity.ArticleLike;
import com.medicare.backend.features.community.entity.ChatGroup;
import com.medicare.backend.features.community.entity.ReportTicket;
import com.medicare.backend.features.community.enums.ReportStatus;
import com.medicare.backend.features.community.repository.ArticleCommentLikeRepository;
import com.medicare.backend.features.community.repository.ArticleCommentRepository;
import com.medicare.backend.features.community.repository.ArticleImageRepository;
import com.medicare.backend.features.community.repository.ArticleLikeRepository;
import com.medicare.backend.features.community.repository.ArticleRepository;
import com.medicare.backend.features.community.repository.ChatGroupRepository;
import com.medicare.backend.features.community.repository.ReportTicketRepository;
import com.medicare.backend.features.community.service.ArticleService;
import com.medicare.backend.features.doctorverification.entity.DoctorVerification;
import com.medicare.backend.features.doctorverification.repository.DoctorVerificationRepository;
import com.medicare.backend.features.doctorverification.service.DoctorCredentialPolicy;
import com.medicare.backend.features.notification.enums.NotificationType;
import com.medicare.backend.features.notification.service.NotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

@Slf4j
@Service
@RequiredArgsConstructor
public class ArticleServiceImpl implements ArticleService {

    static final int MAX_TITLE_LENGTH = 200;
    static final int MAX_CONTENT_LENGTH = 20000;
    static final int MAX_TAGS_LENGTH = 500;
    static final int MAX_COMMENT_LENGTH = 2000;
    static final int MAX_REPORT_REASON_LENGTH = 500;
    static final int MAX_IMAGES = 6;
    static final int MAX_PINNED = 3;
    static final int MAX_PAGE_SIZE = 50;

    static final String NOTIFICATION_REFERENCE = "ARTICLE";
    private static final String MEDIA_PREFIX = "/media/files/";
    /** Only images this server stored under the public article folder are accepted. */
    private static final Pattern ARTICLE_MEDIA_PATH = Pattern.compile(
            "^articles/\\d{4}/(0[1-9]|1[0-2])/[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}\\.(jpg|jpeg|png|webp)$");

    private final ArticleRepository articleRepository;
    private final ArticleLikeRepository articleLikeRepository;
    private final ArticleCommentRepository articleCommentRepository;
    private final ArticleCommentLikeRepository articleCommentLikeRepository;
    private final ArticleImageRepository articleImageRepository;
    private final ReportTicketRepository reportTicketRepository;
    private final ChatGroupRepository chatGroupRepository;
    private final UserRepository userRepository;
    private final DoctorVerificationRepository doctorVerificationRepository;
    private final DoctorCredentialPolicy doctorCredentialPolicy;
    private final NotificationService notificationService;

    // ---------------------------------------------------------------- feed

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ArticleResponse> getFeed(Long authorId, int page, int size) {
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new BadRequestException("Tham số phân trang không hợp lệ");
        }
        PageRequest pageable = PageRequest.of(page, size);
        Page<Article> articles = authorId == null
                ? articleRepository.findLiveFeed(pageable)
                : articleRepository.findLiveByAuthor(requirePositiveId(authorId, "authorId"), pageable);
        List<ArticleResponse> content = mapArticles(articles.getContent(), findCurrentUserOrNull());
        return PageResponse.<ArticleResponse>builder()
                .content(content)
                .page(articles.getNumber())
                .size(articles.getSize())
                .totalElements(articles.getTotalElements())
                .totalPages(articles.getTotalPages())
                .last(articles.isLast())
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ArticleResponse> getLegacyFeed() {
        return getFeed(null, 0, MAX_PAGE_SIZE).getContent();
    }

    @Override
    @Transactional(readOnly = true)
    public ArticleResponse getArticle(Long articleId) {
        Article article = findLiveArticle(articleId);
        return mapArticles(List.of(article), findCurrentUserOrNull()).get(0);
    }

    // ---------------------------------------------------------------- article management

    @Override
    @Transactional
    public ArticleResponse createArticle(CreateArticleRequest request) {
        ArticleDraft draft = validateDraft(request);
        User currentUser = getCurrentUser();
        ensureCanPublish(currentUser);
        Article article = Article.builder()
                .title(draft.title())
                .content(draft.content())
                .tags(draft.tags())
                .author(currentUser)
                .build();
        applyImages(article, draft.imagePaths());
        Article saved = articleRepository.save(article);
        return mapArticles(List.of(saved), currentUser).get(0);
    }

    @Override
    @Transactional
    public ArticleResponse updateArticle(Long articleId, CreateArticleRequest request) {
        requirePositiveId(articleId, "articleId");
        ArticleDraft draft = validateDraft(request);
        User currentUser = getCurrentUser();
        Article article = lockLiveArticle(articleId);
        if (!canEditArticle(article, currentUser)) {
            throw new AccessDeniedException("Bạn chỉ có thể sửa bài viết của chính mình");
        }
        ensureCanPublish(currentUser);

        boolean changed = !Objects.equals(article.getTitle(), draft.title())
                || !Objects.equals(article.getContent(), draft.content())
                || !Objects.equals(article.getTags(), draft.tags())
                || !Objects.equals(storedImagePaths(article), draft.imagePaths());
        article.setTitle(draft.title());
        article.setContent(draft.content());
        article.setTags(draft.tags());
        if (!Objects.equals(storedImagePaths(article), draft.imagePaths())) {
            // Remove old rows before inserting new ones so (article, sort_order) stays unique.
            article.getImages().clear();
            articleRepository.flush();
            applyImages(article, draft.imagePaths());
        }
        if (changed) {
            article.setEditedAt(Instant.now());
        }
        return mapArticles(List.of(articleRepository.save(article)), currentUser).get(0);
    }

    @Override
    @Transactional
    public void deleteArticle(Long articleId) {
        requirePositiveId(articleId, "articleId");
        User currentUser = getCurrentUser();
        Article article = articleRepository.findByIdForUpdate(articleId)
                .orElseThrow(() -> new ResourceNotFoundException("Article", articleId));
        if (article.getDeletedAt() != null) {
            return; // A second delete (double tap, two admins) is a no-op.
        }
        if (!canDeleteArticle(article, currentUser)) {
            throw new AccessDeniedException("Bạn không có quyền xóa bài viết này");
        }
        Instant now = Instant.now();
        article.setDeletedAt(now);
        article.setDeletedBy(currentUser);
        article.setPinnedAt(null);
        articleRepository.save(article);

        resolveReports(reportTicketRepository.findAllByReportedArticleIdAndStatus(articleId, ReportStatus.PENDING),
                currentUser, now);
        List<Long> commentIds = articleCommentRepository.findLiveIdsByArticleId(articleId);
        if (!commentIds.isEmpty()) {
            resolveReports(reportTicketRepository.findAllByReportedArticleCommentIdInAndStatus(
                    commentIds, ReportStatus.PENDING), currentUser, now);
        }

        User author = article.getAuthor();
        if (author != null && !isSameUser(author, currentUser)) {
            notify(author, "Bài cẩm nang đã bị gỡ",
                    "Bài \"" + shorten(article.getTitle(), 80) + "\" đã bị quản trị viên gỡ do vi phạm quy định cộng đồng.",
                    articleId);
        }
    }

    @Override
    @Transactional
    public ArticleResponse setPinned(Long articleId, boolean pinned) {
        requirePositiveId(articleId, "articleId");
        User currentUser = getCurrentUser();
        if (!isAdmin(currentUser)) {
            throw new AccessDeniedException("Chỉ quản trị viên mới được ghim bài viết");
        }
        Article article = lockLiveArticle(articleId);
        if (pinned && article.getPinnedAt() == null) {
            if (articleRepository.countByPinnedAtIsNotNullAndDeletedAtIsNull() >= MAX_PINNED) {
                throw new BadRequestException("Chỉ ghim tối đa " + MAX_PINNED + " bài. Hãy bỏ ghim một bài trước.");
            }
            article.setPinnedAt(Instant.now());
        } else if (!pinned) {
            article.setPinnedAt(null);
        }
        return mapArticles(List.of(articleRepository.save(article)), currentUser).get(0);
    }

    @Override
    @Transactional
    public void reportArticle(Long articleId, ReportPostRequest request) {
        String reason = validateReportReason(request);
        requirePositiveId(articleId, "articleId");
        User currentUser = getCurrentUser();
        Article article = lockLiveArticle(articleId);
        if (isSameUser(article.getAuthor(), currentUser)) {
            throw new BadRequestException("Bạn không thể báo cáo bài viết của chính mình");
        }
        if (isAdmin(currentUser)) {
            throw new BadRequestException("Quản trị viên gỡ bài trực tiếp thay vì báo cáo");
        }
        if (reportTicketRepository.existsByReporterIdAndReportedArticleIdAndStatus(
                currentUser.getId(), articleId, ReportStatus.PENDING)) {
            throw new BadRequestException("Bạn đã báo cáo bài viết này");
        }
        reportTicketRepository.save(ReportTicket.builder()
                .reportedArticle(article)
                .reporter(currentUser)
                .reason(reason)
                .build());
    }

    @Override
    @Transactional
    public ArticleLikeResponse toggleArticleLike(Long articleId) {
        requirePositiveId(articleId, "articleId");
        User currentUser = getCurrentUser();
        Article article = lockLiveArticle(articleId);
        boolean likedByMe;
        var existing = articleLikeRepository.findByArticleIdAndUserId(articleId, currentUser.getId());
        if (existing.isPresent()) {
            articleLikeRepository.delete(existing.get());
            likedByMe = false;
        } else {
            articleLikeRepository.save(ArticleLike.builder().article(article).user(currentUser).build());
            likedByMe = true;
        }
        return ArticleLikeResponse.builder()
                .articleId(articleId)
                .likedByMe(likedByMe)
                .likeCount(articleLikeRepository.countByArticleId(articleId))
                .build();
    }

    // ---------------------------------------------------------------- comments

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ArticleCommentResponse> getComments(Long articleId, int page, int size) {
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new BadRequestException("Tham số phân trang không hợp lệ");
        }
        Article article = findLiveArticle(articleId);
        Page<ArticleComment> roots = articleCommentRepository.findThreadRoots(article.getId(), PageRequest.of(page, size));
        List<ArticleCommentResponse> content = mapThreads(roots.getContent(), article, findCurrentUserOrNull());
        return PageResponse.<ArticleCommentResponse>builder()
                .content(content)
                .page(roots.getNumber())
                .size(roots.getSize())
                .totalElements(roots.getTotalElements())
                .totalPages(roots.getTotalPages())
                .last(roots.isLast())
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ArticleCommentResponse> getLegacyComments(Long articleId) {
        return getComments(articleId, 0, MAX_PAGE_SIZE).getContent();
    }

    @Override
    @Transactional
    public ArticleCommentResponse createComment(Long articleId, CreateArticleCommentRequest request) {
        if (request == null) {
            throw new BadRequestException("Thông tin bình luận không được để trống");
        }
        requirePositiveId(articleId, "articleId");
        String content = requireBoundedText(request.getContent(), "Nội dung bình luận không được để trống",
                MAX_COMMENT_LENGTH, "Nội dung bình luận");
        User currentUser = getCurrentUser();
        Article article = findLiveArticle(articleId);

        ArticleComment parent = null;
        if (request.getParentCommentId() != null) {
            ArticleComment target = articleCommentRepository.findById(requirePositiveId(request.getParentCommentId(), "parentCommentId"))
                    .orElseThrow(() -> new ResourceNotFoundException("ArticleComment", request.getParentCommentId()));
            if (target.getArticle() == null || !Objects.equals(target.getArticle().getId(), articleId)) {
                throw new BadRequestException("Bình luận được trả lời không thuộc bài viết này");
            }
            if (target.getDeletedAt() != null) {
                throw new BadRequestException("Bình luận này đã bị xóa");
            }
            // Replies stay one level deep: answering a reply attaches to its thread root.
            parent = target.getParent() != null ? target.getParent() : target;
        }

        ArticleComment saved = articleCommentRepository.save(ArticleComment.builder()
                .article(article)
                .author(currentUser)
                .content(content)
                .parent(parent)
                .build());
        notifyAboutComment(article, saved, request.getParentCommentId(), currentUser);
        return mapComment(saved, article, currentUser, 0, false, List.of());
    }

    @Override
    @Transactional
    public ArticleCommentResponse updateComment(Long commentId, CreateArticleCommentRequest request) {
        if (request == null) {
            throw new BadRequestException("Thông tin bình luận không được để trống");
        }
        requirePositiveId(commentId, "commentId");
        String content = requireBoundedText(request.getContent(), "Nội dung bình luận không được để trống",
                MAX_COMMENT_LENGTH, "Nội dung bình luận");
        User currentUser = getCurrentUser();
        ArticleComment comment = lockLiveComment(commentId);
        if (!isSameUser(comment.getAuthor(), currentUser)) {
            throw new AccessDeniedException("Bạn chỉ có thể sửa bình luận của chính mình");
        }
        if (!content.equals(comment.getContent())) {
            comment.setContent(content);
            comment.setEditedAt(Instant.now());
        }
        ArticleComment saved = articleCommentRepository.save(comment);
        boolean likedByMe = articleCommentLikeRepository.findByCommentIdAndUserId(commentId, currentUser.getId()).isPresent();
        return mapComment(saved, saved.getArticle(), currentUser,
                articleCommentLikeRepository.countByCommentId(commentId), likedByMe, List.of());
    }

    @Override
    @Transactional
    public void deleteComment(Long commentId) {
        requirePositiveId(commentId, "commentId");
        User currentUser = getCurrentUser();
        ArticleComment comment = articleCommentRepository.findByIdForUpdate(commentId)
                .orElseThrow(() -> new ResourceNotFoundException("ArticleComment", commentId));
        if (comment.getDeletedAt() != null) {
            return;
        }
        if (!canDeleteComment(comment, comment.getArticle(), currentUser)) {
            throw new AccessDeniedException("Bạn không có quyền xóa bình luận này");
        }
        Instant now = Instant.now();
        comment.setDeletedAt(now);
        comment.setDeletedBy(currentUser);
        articleCommentRepository.save(comment);
        resolveReports(reportTicketRepository.findAllByReportedArticleCommentIdInAndStatus(
                List.of(commentId), ReportStatus.PENDING), currentUser, now);
    }

    @Override
    @Transactional
    public CommentLikeResponse toggleCommentLike(Long commentId) {
        requirePositiveId(commentId, "commentId");
        User currentUser = getCurrentUser();
        ArticleComment comment = lockLiveComment(commentId);
        boolean likedByMe;
        var existing = articleCommentLikeRepository.findByCommentIdAndUserId(commentId, currentUser.getId());
        if (existing.isPresent()) {
            articleCommentLikeRepository.delete(existing.get());
            likedByMe = false;
        } else {
            articleCommentLikeRepository.save(ArticleCommentLike.builder().comment(comment).user(currentUser).build());
            likedByMe = true;
        }
        return CommentLikeResponse.builder()
                .commentId(commentId)
                .likedByMe(likedByMe)
                .likeCount(articleCommentLikeRepository.countByCommentId(commentId))
                .build();
    }

    @Override
    @Transactional
    public void reportComment(Long commentId, ReportPostRequest request) {
        String reason = validateReportReason(request);
        requirePositiveId(commentId, "commentId");
        User currentUser = getCurrentUser();
        ArticleComment comment = lockLiveComment(commentId);
        if (isSameUser(comment.getAuthor(), currentUser)) {
            throw new BadRequestException("Bạn không thể báo cáo bình luận của chính mình");
        }
        if (isAdmin(currentUser)) {
            throw new BadRequestException("Quản trị viên xóa bình luận trực tiếp thay vì báo cáo");
        }
        if (reportTicketRepository.existsByReporterIdAndReportedArticleCommentIdAndStatus(
                currentUser.getId(), commentId, ReportStatus.PENDING)) {
            throw new BadRequestException("Bạn đã báo cáo bình luận này");
        }
        reportTicketRepository.save(ReportTicket.builder()
                .reportedArticleComment(comment)
                .reporter(currentUser)
                .reason(reason)
                .build());
    }

    // ---------------------------------------------------------------- author card

    @Override
    @Transactional(readOnly = true)
    public ArticleAuthorCardResponse getAuthorCard(Long userId) {
        requirePositiveId(userId, "userId");
        User viewer = getCurrentUser();
        User author = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", userId));
        ArticleAuthorCardResponse.ArticleAuthorCardResponseBuilder card = ArticleAuthorCardResponse.builder()
                .userId(author.getId())
                .fullName(author.getFullName())
                .avatarUrl(author.getAvatarUrl())
                .role(author.getRole() != null ? author.getRole().name() : null);
        if (author.getRole() == Role.ADMIN) {
            return card.articleCount(articleRepository.countByAuthorIdAndDeletedAtIsNull(author.getId())).build();
        }
        if (author.getRole() != Role.DOCTOR) {
            // Patients' details stay private: name and avatar only.
            return card.build();
        }
        DoctorVerification verification = doctorVerificationRepository.findByUserId(author.getId()).orElse(null);
        String specialty = verification != null ? verification.getSpecialty() : null;
        boolean eligible = Boolean.TRUE.equals(author.getIsActive()) && doctorCredentialPolicy.isEligibleDoctor(author);
        ChatGroup privateGroup = chatGroupRepository.findByLeadDoctorIdAndIsPrivateTrue(author.getId()).orElse(null);
        ChatGroup specialtyGroup = specialty != null
                ? chatGroupRepository.findFirstByCategoryIgnoreCaseAndIsPrivateFalse(specialty).orElse(null)
                : null;
        return card
                .specialty(specialty)
                .hospitalName(verification != null ? verification.getHospitalName() : null)
                .verifiedDoctor(eligible)
                .acceptingBookings(eligible)
                .articleCount(articleRepository.countByAuthorIdAndDeletedAtIsNull(author.getId()))
                .privateGroupId(privateGroup != null ? privateGroup.getId() : null)
                .specialtyGroupId(specialtyGroup != null ? specialtyGroup.getId() : null)
                .canBook(eligible && viewer.getRole() == Role.USER)
                .build();
    }

    // ---------------------------------------------------------------- permissions

    private boolean canEditArticle(Article article, User user) {
        return user != null && isSameUser(article.getAuthor(), user)
                && (user.getRole() == Role.DOCTOR || user.getRole() == Role.ADMIN);
    }

    private boolean canDeleteArticle(Article article, User user) {
        return user != null && (isAdmin(user) || isSameUser(article.getAuthor(), user));
    }

    private boolean canReportArticle(Article article, User user) {
        return user != null && !isAdmin(user) && !isSameUser(article.getAuthor(), user);
    }

    private boolean canDeleteComment(ArticleComment comment, Article article, User user) {
        return user != null && (isAdmin(user)
                || isSameUser(comment.getAuthor(), user)
                || (article != null && isSameUser(article.getAuthor(), user)));
    }

    private void ensureCanPublish(User user) {
        if (user.getRole() == Role.ADMIN) {
            return;
        }
        if (user.getRole() != Role.DOCTOR) {
            throw new AccessDeniedException("Chỉ bác sĩ đủ điều kiện hoặc quản trị viên mới được đăng bài");
        }
        if (!Boolean.TRUE.equals(user.getIsActive())) {
            throw new BadRequestException("Tài khoản bác sĩ đã bị khóa");
        }
        if (!doctorCredentialPolicy.isEligibleDoctor(user)) {
            throw new AccessDeniedException("Bác sĩ không còn quyền đăng bài do hồ sơ chứng chỉ chưa hợp lệ");
        }
    }

    // ---------------------------------------------------------------- mapping

    private List<ArticleResponse> mapArticles(List<Article> articles, User viewer) {
        if (articles.isEmpty()) {
            return List.of();
        }
        List<Long> ids = articles.stream().map(Article::getId).filter(Objects::nonNull).toList();
        Map<Long, Long> likeCounts = new HashMap<>();
        Map<Long, Long> commentCounts = new HashMap<>();
        Set<Long> liked = new HashSet<>();
        Map<Long, List<String>> images = new HashMap<>();
        if (!ids.isEmpty()) {
            articleLikeRepository.countByArticleIdIn(ids)
                    .forEach(row -> likeCounts.put(row.getArticleId(), safeCount(row.getCount())));
            articleCommentRepository.countLiveByArticleIdIn(ids)
                    .forEach(row -> commentCounts.put(row.getArticleId(), safeCount(row.getCount())));
            if (viewer != null) {
                liked.addAll(articleLikeRepository.findArticleIdsLikedByUser(ids, viewer.getId()));
            }
            for (ArticleImage image : articleImageRepository.findAllByArticleIdIn(ids)) {
                images.computeIfAbsent(image.getArticle().getId(), key -> new ArrayList<>())
                        .add(publicImageUrl(image.getImageUrl()));
            }
        }

        Set<Long> doctorIds = new HashSet<>();
        for (Article article : articles) {
            User author = article.getAuthor();
            if (author != null && author.getId() != null && author.getRole() == Role.DOCTOR) {
                doctorIds.add(author.getId());
            }
        }
        Map<Long, DoctorVerification> verifications = new HashMap<>();
        Map<Long, ChatGroup> privateGroups = new HashMap<>();
        Map<String, ChatGroup> specialtyGroups = new HashMap<>();
        if (!doctorIds.isEmpty()) {
            for (DoctorVerification verification : doctorVerificationRepository.findAllByUserIdIn(doctorIds)) {
                if (verification.getUser() != null) {
                    verifications.put(verification.getUser().getId(), verification);
                }
            }
            for (ChatGroup group : chatGroupRepository.findByLeadDoctorIdInAndIsPrivateTrue(doctorIds)) {
                if (group.getLeadDoctor() != null) {
                    privateGroups.put(group.getLeadDoctor().getId(), group);
                }
            }
            Set<String> specialties = new HashSet<>();
            verifications.values().forEach(v -> {
                if (v.getSpecialty() != null && !v.getSpecialty().isBlank()) {
                    specialties.add(v.getSpecialty().trim().toLowerCase(Locale.ROOT));
                }
            });
            if (!specialties.isEmpty()) {
                for (ChatGroup group : chatGroupRepository.findByIsPrivateFalseAndCategoryInIgnoreCase(specialties)) {
                    if (group.getCategory() != null) {
                        specialtyGroups.putIfAbsent(group.getCategory().trim().toLowerCase(Locale.ROOT), group);
                    }
                }
            }
        }

        List<ArticleResponse> result = new ArrayList<>(articles.size());
        for (Article article : articles) {
            User author = article.getAuthor();
            Long authorId = author != null ? author.getId() : null;
            DoctorVerification verification = authorId != null ? verifications.get(authorId) : null;
            String specialty = verification != null ? verification.getSpecialty() : null;
            ChatGroup privateGroup = authorId != null ? privateGroups.get(authorId) : null;
            ChatGroup specialtyGroup = specialty != null
                    ? specialtyGroups.get(specialty.trim().toLowerCase(Locale.ROOT))
                    : null;
            List<String> imageUrls = images.getOrDefault(article.getId(), List.of());
            if (imageUrls.isEmpty() && article.getImageUrl() != null) {
                imageUrls = List.of(publicImageUrl(article.getImageUrl()));
            }
            result.add(ArticleResponse.builder()
                    .id(article.getId())
                    .title(article.getTitle())
                    .content(article.getContent())
                    .tags(article.getTags())
                    .imageUrl(imageUrls.isEmpty() ? null : imageUrls.get(0))
                    .imageUrls(imageUrls)
                    .authorId(authorId)
                    .authorName(author != null ? author.getFullName() : null)
                    .authorAvatarUrl(author != null ? author.getAvatarUrl() : null)
                    .authorRole(author != null && author.getRole() != null ? author.getRole().name() : null)
                    .authorSpecialty(specialty)
                    .authorHospitalName(verification != null ? verification.getHospitalName() : null)
                    .authorPrivateGroupId(privateGroup != null ? privateGroup.getId() : null)
                    .authorSpecialtyGroupId(specialtyGroup != null ? specialtyGroup.getId() : null)
                    .createdAt(article.getCreatedAt())
                    .editedAt(article.getEditedAt())
                    .pinnedAt(article.getPinnedAt())
                    .pinned(article.getPinnedAt() != null)
                    .likeCount(likeCounts.getOrDefault(article.getId(), 0L))
                    .commentCount(commentCounts.getOrDefault(article.getId(), 0L))
                    .likedByMe(liked.contains(article.getId()))
                    .canEdit(canEditArticle(article, viewer))
                    .canDelete(canDeleteArticle(article, viewer))
                    .canPin(viewer != null && isAdmin(viewer))
                    .canReport(canReportArticle(article, viewer))
                    .build());
        }
        return result;
    }

    private List<ArticleCommentResponse> mapThreads(List<ArticleComment> roots, Article article, User viewer) {
        if (roots.isEmpty()) {
            return List.of();
        }
        List<Long> rootIds = roots.stream().map(ArticleComment::getId).toList();
        Map<Long, List<ArticleComment>> repliesByRoot = new LinkedHashMap<>();
        for (ArticleComment reply : articleCommentRepository.findLiveRepliesByParentIdIn(rootIds)) {
            repliesByRoot.computeIfAbsent(reply.getParent().getId(), key -> new ArrayList<>()).add(reply);
        }
        List<Long> allIds = new ArrayList<>(rootIds);
        repliesByRoot.values().forEach(list -> list.forEach(reply -> allIds.add(reply.getId())));
        Map<Long, Long> likeCounts = new HashMap<>();
        articleCommentLikeRepository.countByCommentIdIn(allIds)
                .forEach(row -> likeCounts.put(row.getCommentId(), safeCount(row.getCount())));
        Set<Long> liked = viewer == null
                ? Set.of()
                : new HashSet<>(articleCommentLikeRepository.findCommentIdsLikedByUser(allIds, viewer.getId()));

        List<ArticleCommentResponse> result = new ArrayList<>(roots.size());
        for (ArticleComment root : roots) {
            List<ArticleCommentResponse> replies = repliesByRoot.getOrDefault(root.getId(), List.of()).stream()
                    .map(reply -> mapComment(reply, article, viewer,
                            likeCounts.getOrDefault(reply.getId(), 0L), liked.contains(reply.getId()), List.of()))
                    .toList();
            result.add(mapComment(root, article, viewer,
                    likeCounts.getOrDefault(root.getId(), 0L), liked.contains(root.getId()), replies));
        }
        return result;
    }

    private ArticleCommentResponse mapComment(
            ArticleComment comment,
            Article article,
            User viewer,
            long likeCount,
            boolean likedByMe,
            List<ArticleCommentResponse> replies
    ) {
        boolean deleted = comment.getDeletedAt() != null;
        User author = comment.getAuthor();
        return ArticleCommentResponse.builder()
                .id(comment.getId())
                .articleId(article != null ? article.getId() : null)
                .parentCommentId(comment.getParent() != null ? comment.getParent().getId() : null)
                .authorId(deleted || author == null ? null : author.getId())
                .authorName(deleted || author == null ? null : author.getFullName())
                .authorAvatarUrl(deleted || author == null ? null : author.getAvatarUrl())
                .authorRole(deleted || author == null || author.getRole() == null ? null : author.getRole().name())
                .content(deleted ? null : comment.getContent())
                .createdAt(comment.getCreatedAt())
                .editedAt(deleted ? null : comment.getEditedAt())
                .deleted(deleted)
                .likeCount(deleted ? 0 : likeCount)
                .likedByMe(!deleted && likedByMe)
                .canEdit(!deleted && viewer != null && isSameUser(author, viewer))
                .canDelete(!deleted && canDeleteComment(comment, article, viewer))
                .canReport(!deleted && viewer != null && !isAdmin(viewer) && !isSameUser(author, viewer))
                .replies(replies)
                .build();
    }

    // ---------------------------------------------------------------- notifications

    private void notifyAboutComment(Article article, ArticleComment comment, Long answeredCommentId, User actor) {
        String actorName = actor.getFullName() != null ? actor.getFullName() : "Một thành viên";
        String title = shorten(article.getTitle(), 60);
        Set<Long> notified = new HashSet<>();
        notified.add(actor.getId());

        if (answeredCommentId != null) {
            articleCommentRepository.findById(answeredCommentId)
                    .map(ArticleComment::getAuthor)
                    .filter(target -> target != null && notified.add(target.getId()))
                    .ifPresent(target -> notify(target, "Có người trả lời bình luận của bạn",
                            actorName + " đã trả lời bạn trong bài \"" + title + "\": " + shorten(comment.getContent(), 80),
                            article.getId()));
        }
        User author = article.getAuthor();
        if (author != null && notified.add(author.getId())) {
            notify(author, "Bình luận mới trên bài cẩm nang",
                    actorName + " đã bình luận bài \"" + title + "\": " + shorten(comment.getContent(), 80),
                    article.getId());
        }
    }

    private void notify(User recipient, String title, String message, Long articleId) {
        try {
            notificationService.createNotificationForUser(recipient, title, message, NotificationType.SYSTEM,
                    NOTIFICATION_REFERENCE, articleId);
        } catch (RuntimeException ex) {
            // A failed notification must not undo the comment or the moderation action.
            log.warn("Could not notify user {} about article {}", recipient.getId(), articleId, ex);
        }
    }

    // ---------------------------------------------------------------- helpers

    private record ArticleDraft(String title, String content, String tags, List<String> imagePaths) {
    }

    private ArticleDraft validateDraft(CreateArticleRequest request) {
        if (request == null) {
            throw new BadRequestException("Thông tin bài viết không được để trống");
        }
        String title = requireBoundedText(request.getTitle(), "Tiêu đề bài viết không được để trống",
                MAX_TITLE_LENGTH, "Tiêu đề bài viết");
        String content = requireBoundedText(request.getContent(), "Nội dung bài viết không được để trống",
                MAX_CONTENT_LENGTH, "Nội dung bài viết");
        String tags = normalizeOptional(request.getTags());
        if (tags != null && tags.length() > MAX_TAGS_LENGTH) {
            throw new BadRequestException("Thẻ không được vượt quá " + MAX_TAGS_LENGTH + " ký tự");
        }
        List<String> rawImages = request.getImageUrls() != null
                ? request.getImageUrls()
                : (normalizeOptional(request.getImageUrl()) != null ? List.of(request.getImageUrl()) : List.of());
        if (rawImages.size() > MAX_IMAGES) {
            throw new BadRequestException("Mỗi bài viết có tối đa " + MAX_IMAGES + " ảnh");
        }
        List<String> paths = new ArrayList<>();
        for (String raw : rawImages) {
            String path = toStoredImagePath(raw);
            if (!paths.contains(path)) {
                paths.add(path);
            }
        }
        return new ArticleDraft(title, content, tags, paths);
    }

    /** Accepts the URL returned by /media/upload or its relative path; stores "articles/…". */
    static String toStoredImagePath(String raw) {
        String value = raw == null ? "" : raw.trim();
        int marker = value.indexOf(MEDIA_PREFIX);
        if (marker >= 0) {
            value = value.substring(marker + MEDIA_PREFIX.length());
        }
        int query = value.indexOf('?');
        if (query >= 0) {
            value = value.substring(0, query);
        }
        if (!ARTICLE_MEDIA_PATH.matcher(value).matches()) {
            throw new BadRequestException("Ảnh bài viết phải được tải lên qua MediCare");
        }
        return value;
    }

    /** Stored paths become API-relative URLs; legacy absolute URLs pass through. */
    public static String publicImageUrl(String stored) {
        if (stored == null) {
            return null;
        }
        if (stored.startsWith("http://") || stored.startsWith("https://") || stored.startsWith("/")) {
            return stored;
        }
        return MEDIA_PREFIX + stored;
    }

    private void applyImages(Article article, List<String> paths) {
        for (int index = 0; index < paths.size(); index++) {
            article.getImages().add(ArticleImage.builder()
                    .article(article)
                    .imageUrl(paths.get(index))
                    .sortOrder(index)
                    .build());
        }
        article.setImageUrl(paths.isEmpty() ? null : paths.get(0));
    }

    private List<String> storedImagePaths(Article article) {
        if (!article.getImages().isEmpty()) {
            return article.getImages().stream().map(ArticleImage::getImageUrl).toList();
        }
        return article.getImageUrl() != null ? List.of(article.getImageUrl()) : List.of();
    }

    private Article findLiveArticle(Long articleId) {
        requirePositiveId(articleId, "articleId");
        Article article = articleRepository.findById(articleId)
                .orElseThrow(() -> new ResourceNotFoundException("Article", articleId));
        if (article.getDeletedAt() != null) {
            throw new BadRequestException("Bài viết đã bị xóa");
        }
        return article;
    }

    private Article lockLiveArticle(Long articleId) {
        Article article = articleRepository.findByIdForUpdate(articleId)
                .orElseThrow(() -> new ResourceNotFoundException("Article", articleId));
        if (article.getDeletedAt() != null) {
            throw new BadRequestException("Bài viết đã bị xóa");
        }
        return article;
    }

    private ArticleComment lockLiveComment(Long commentId) {
        ArticleComment comment = articleCommentRepository.findByIdForUpdate(commentId)
                .orElseThrow(() -> new ResourceNotFoundException("ArticleComment", commentId));
        if (comment.getDeletedAt() != null) {
            throw new BadRequestException("Bình luận này đã bị xóa");
        }
        if (comment.getArticle() == null || comment.getArticle().getDeletedAt() != null) {
            throw new BadRequestException("Bài viết đã bị xóa");
        }
        return comment;
    }

    private void resolveReports(Collection<ReportTicket> reports, User resolver, Instant now) {
        for (ReportTicket report : reports) {
            report.setStatus(ReportStatus.RESOLVED);
            report.setResolvedBy(resolver);
            report.setResolvedAt(now);
            reportTicketRepository.save(report);
        }
    }

    private String validateReportReason(ReportPostRequest request) {
        if (request == null) {
            throw new BadRequestException("Thông tin báo cáo không được để trống");
        }
        return requireBoundedText(request.getReason(), "Lý do báo cáo không được để trống",
                MAX_REPORT_REASON_LENGTH, "Lý do báo cáo");
    }

    private static boolean isAdmin(User user) {
        return user != null && user.getRole() == Role.ADMIN;
    }

    private static boolean isSameUser(User left, User right) {
        return left != null && right != null && left.getId() != null && left.getId().equals(right.getId());
    }

    private static long safeCount(Long count) {
        return count != null ? count : 0L;
    }

    private static String shorten(String value, int max) {
        if (value == null) {
            return "";
        }
        String trimmed = value.trim();
        return trimmed.length() <= max ? trimmed : trimmed.substring(0, max - 1) + "…";
    }

    private static String normalizeOptional(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static String requireBoundedText(String value, String requiredMessage, int maxLength, String label) {
        String normalized = normalizeOptional(value);
        if (normalized == null) {
            throw new BadRequestException(requiredMessage);
        }
        if (normalized.length() > maxLength) {
            throw new BadRequestException(label + " không được vượt quá " + maxLength + " ký tự");
        }
        return normalized;
    }

    private static Long requirePositiveId(Long id, String fieldName) {
        if (id == null || id <= 0) {
            throw new BadRequestException(fieldName + " không hợp lệ");
        }
        return id;
    }

    private User getCurrentUser() {
        User user = findCurrentUserOrNull();
        if (user == null) {
            throw new UnauthorizedException("Vui lòng đăng nhập");
        }
        return user;
    }

    private User findCurrentUserOrNull() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return null;
        }
        if (authentication.getPrincipal() instanceof User user) {
            return user;
        }
        String email = authentication.getName();
        if (email == null || "anonymousUser".equals(email)) {
            return null;
        }
        return userRepository.findByEmail(email).orElse(null);
    }
}
