package com.medicare.backend.features.community.controller;

import com.medicare.backend.core.api.ApiResponse;
import com.medicare.backend.core.api.PageResponse;
import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.core.exception.ResourceNotFoundException;
import com.medicare.backend.features.chat.entity.GroupChatMessage;
import com.medicare.backend.features.chat.repository.GroupChatMessageRepository;
import com.medicare.backend.features.community.dto.response.AdminReportSummaryResponse;
import com.medicare.backend.features.community.entity.ArticleComment;
import com.medicare.backend.features.community.entity.GroupPost;
import com.medicare.backend.features.community.entity.GroupPostComment;
import com.medicare.backend.features.community.entity.ReportTicket;
import com.medicare.backend.features.community.enums.ReportStatus;
import com.medicare.backend.features.community.repository.GroupPostCommentRepository;
import com.medicare.backend.features.community.repository.ReportTicketRepository;
import com.medicare.backend.features.community.service.ArticleService;
import com.medicare.backend.features.community.service.CommunityKnowledgeService;
import com.medicare.backend.features.community.service.impl.ArticleServiceImpl;
import com.medicare.backend.features.community.entity.Article;
import com.medicare.backend.features.auth.entity.User;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.data.web.PageableDefault;

import java.util.List;
import java.util.Locale;

@RestController
@RequestMapping("/admin")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class AdminModerationController {

    private static final int MAX_REPORT_PAGE_SIZE = 100;

    private final ReportTicketRepository reportTicketRepository;
    private final GroupChatMessageRepository groupChatMessageRepository;
    private final CommunityKnowledgeService communityKnowledgeService;
    private final GroupPostCommentRepository groupPostCommentRepository;
    private final ArticleService articleService;

    @GetMapping("/reports")
    @Transactional(readOnly = true)
    public ApiResponse<List<AdminReportSummaryResponse>> getReports(
            @RequestParam(name = "status", defaultValue = "PENDING") String status,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "20") int size
    ) {
        if (page < 0 || size < 1 || size > MAX_REPORT_PAGE_SIZE) {
            throw new BadRequestException("Tham số phân trang không hợp lệ");
        }
        ReportStatus reportStatus = parseStatus(status);
        List<AdminReportSummaryResponse> reports = reportTicketRepository
                .findAllByStatusOrderByCreatedAtDescIdDesc(reportStatus, PageRequest.of(page, size))
                .getContent()
                .stream()
                .map(this::toResponse)
                .toList();
        return ApiResponse.success(reports);
    }

    @GetMapping("/reports/v2")
    @Transactional(readOnly = true)
    public ApiResponse<PageResponse<AdminReportSummaryResponse>> getReportsPage(
            @RequestParam(name = "status", defaultValue = "PENDING") String status,
            @PageableDefault(size = 20, sort = {"createdAt", "id"}, direction = Sort.Direction.DESC)
            Pageable pageable
    ) {
        if (pageable.getPageNumber() < 0 || pageable.getPageSize() < 1
                || pageable.getPageSize() > MAX_REPORT_PAGE_SIZE) {
            throw new BadRequestException("Tham số phân trang không hợp lệ");
        }
        ReportStatus reportStatus = parseStatus(status);
        PageResponse<AdminReportSummaryResponse> reports = PageResponse.of(
                reportTicketRepository
                        .findAllByStatusOrderByCreatedAtDescIdDesc(reportStatus, pageable)
                        .map(this::toResponse));
        return ApiResponse.success("Lấy danh sách báo cáo thành công", reports);
    }

    @DeleteMapping("/posts/{postId}")
    @Transactional
    public ApiResponse<Void> deletePost(@PathVariable("postId") Long postId) {
        communityKnowledgeService.deleteGroupPost(postId);
        return ApiResponse.success("Đã xóa bài viết vi phạm", null);
    }

    /** Article comment: soft delete so the report history keeps its target. */
    @DeleteMapping("/comments/{commentId}")
    public ApiResponse<Void> deleteComment(@PathVariable("commentId") Long commentId) {
        articleService.deleteComment(commentId);
        return ApiResponse.success("Đã gỡ bình luận vi phạm", null);
    }

    @DeleteMapping("/articles/{articleId}")
    public ApiResponse<Void> deleteArticle(@PathVariable("articleId") Long articleId) {
        articleService.deleteArticle(articleId);
        return ApiResponse.success("Đã gỡ bài cẩm nang vi phạm", null);
    }

    @DeleteMapping("/group-post-comments/{commentId}")
    @Transactional
    public ApiResponse<Void> deleteGroupPostComment(
            @PathVariable("commentId") Long commentId,
            @AuthenticationPrincipal User currentAdmin) {
        GroupPostComment comment = groupPostCommentRepository.findById(commentId)
                .orElseThrow(() -> new ResourceNotFoundException("GroupPostComment", commentId));
        resolveCommentReports(commentId, currentAdmin);
        if (comment.getDeletedAt() == null) {
            comment.setDeletedAt(java.time.Instant.now());
            comment.setDeletedBy(currentAdmin);
            groupPostCommentRepository.save(comment);
        }
        return ApiResponse.success("Đã gỡ bình luận vi phạm", null);
    }

    @DeleteMapping("/messages/{messageId}")
    @Transactional
    public ApiResponse<Void> deleteMessage(
            @PathVariable("messageId") Long messageId,
            @AuthenticationPrincipal User currentAdmin) {
        GroupChatMessage message = groupChatMessageRepository.findById(messageId)
                .orElseThrow(() -> new ResourceNotFoundException("GroupChatMessage", messageId));
        reportTicketRepository.findAllByReportedChatMessageId(messageId).forEach(report -> {
            if (report.getStatus() == ReportStatus.PENDING) {
                report.setStatus(ReportStatus.RESOLVED);
                report.setResolvedBy(currentAdmin);
                report.setResolvedAt(java.time.Instant.now());
            }
            report.setReportedChatMessage(null);
            reportTicketRepository.save(report);
        });
        groupChatMessageRepository.delete(message);
        return ApiResponse.success("Da xoa tin nhan vi pham", null);
    }

    @PatchMapping("/reports/{reportId}/dismiss")
    @Transactional
    public ApiResponse<Void> dismissReport(
            @PathVariable("reportId") Long reportId,
            @AuthenticationPrincipal User currentAdmin) {
        ReportTicket report = reportTicketRepository.findById(reportId)
                .orElseThrow(() -> new ResourceNotFoundException("ReportTicket", reportId));
        if (report.getStatus() != ReportStatus.PENDING) {
            throw new BadRequestException("Báo cáo đã được xử lý");
        }
        report.setStatus(ReportStatus.DISMISSED);
        report.setResolvedBy(currentAdmin);
        report.setResolvedAt(java.time.Instant.now());
        reportTicketRepository.save(report);
        return ApiResponse.success("Đã bỏ qua báo cáo", null);
    }

    @PostMapping("/groups/{groupId}/freeze")
    public ApiResponse<Void> freezeGroup(
            @PathVariable("groupId") Long groupId,
            @RequestParam("reason") String reason) {
        communityKnowledgeService.freezeGroup(groupId, reason);
        return ApiResponse.success("Da tam khoa nhom", null);
    }

    @PostMapping("/groups/{groupId}/unfreeze")
    public ApiResponse<Void> unfreezeGroup(
            @PathVariable("groupId") Long groupId,
            @RequestParam("reason") String reason) {
        communityKnowledgeService.unfreezeGroup(groupId, reason);
        return ApiResponse.success("Da mo khoa nhom", null);
    }

    private void resolveCommentReports(Long commentId, User currentAdmin) {
        reportTicketRepository.findAllByReportedCommentId(commentId).forEach(report -> {
            if (report.getStatus() == ReportStatus.PENDING) {
                report.setStatus(ReportStatus.RESOLVED);
                report.setResolvedBy(currentAdmin);
                report.setResolvedAt(java.time.Instant.now());
            }
            reportTicketRepository.save(report);
        });
    }

    private AdminReportSummaryResponse toResponse(ReportTicket ticket) {
        GroupPost post = ticket.getReportedPost();
        GroupChatMessage message = ticket.getReportedChatMessage();
        GroupPostComment comment = ticket.getReportedComment();
        Article article = ticket.getReportedArticle();
        ArticleComment articleComment = ticket.getReportedArticleComment();
        if (article != null || articleComment != null) {
            return toArticleReportResponse(ticket, article, articleComment);
        }
        return AdminReportSummaryResponse.builder()
                .id(ticket.getId())
                .postId(post != null ? post.getId() : null)
                .messageId(message != null ? message.getId() : null)
                .commentId(comment != null ? comment.getId() : null)
                .contentType(comment != null ? "COMMENT" : (message != null ? "MESSAGE" : "POST"))
                .reporterId(ticket.getReporter() != null ? ticket.getReporter().getId() : null)
                .reporterName(ticket.getReporter() != null ? ticket.getReporter().getFullName() : null)
                .reporterEmail(ticket.getReporter() != null ? ticket.getReporter().getEmail() : null)
                .reason(ticket.getReason())
                .previewText(comment != null ? comment.getContent() : (message != null ? message.getContent() : (post != null ? post.getContent() : null)))
                .previewImageUrl(post != null ? post.getImageUrl() : null)
                .contentAuthorName(resolveContentAuthorName(post, message, comment))
                .contentRemoved(comment != null ? comment.getDeletedAt() != null
                        : post != null && post.getDeletedAt() != null)
                .status(ticket.getStatus() != null ? ticket.getStatus().name() : ReportStatus.PENDING.name())
                .resolvedById(ticket.getResolvedBy() != null ? ticket.getResolvedBy().getId() : null)
                .resolvedByName(ticket.getResolvedBy() != null ? ticket.getResolvedBy().getFullName() : null)
                .resolvedAt(ticket.getResolvedAt())
                .createdAt(ticket.getCreatedAt())
                .build();
    }

    private AdminReportSummaryResponse toArticleReportResponse(
            ReportTicket ticket, Article article, ArticleComment articleComment) {
        boolean isComment = articleComment != null;
        User author = isComment ? articleComment.getAuthor() : article.getAuthor();
        Article owner = isComment ? articleComment.getArticle() : article;
        return AdminReportSummaryResponse.builder()
                .id(ticket.getId())
                .articleId(owner != null ? owner.getId() : null)
                .articleCommentId(isComment ? articleComment.getId() : null)
                .articleTitle(owner != null ? owner.getTitle() : null)
                .contentType(isComment ? "ARTICLE_COMMENT" : "ARTICLE")
                .reporterId(ticket.getReporter() != null ? ticket.getReporter().getId() : null)
                .reporterName(ticket.getReporter() != null ? ticket.getReporter().getFullName() : null)
                .reporterEmail(ticket.getReporter() != null ? ticket.getReporter().getEmail() : null)
                .reason(ticket.getReason())
                .previewText(isComment ? articleComment.getContent() : article.getContent())
                .previewImageUrl(!isComment && article.getImageUrl() != null
                        ? ArticleServiceImpl.publicImageUrl(article.getImageUrl()) : null)
                .contentAuthorName(author != null ? author.getFullName() : null)
                .contentRemoved(isComment ? articleComment.getDeletedAt() != null
                        : article.getDeletedAt() != null)
                .status(ticket.getStatus() != null ? ticket.getStatus().name() : ReportStatus.PENDING.name())
                .resolvedById(ticket.getResolvedBy() != null ? ticket.getResolvedBy().getId() : null)
                .resolvedByName(ticket.getResolvedBy() != null ? ticket.getResolvedBy().getFullName() : null)
                .resolvedAt(ticket.getResolvedAt())
                .createdAt(ticket.getCreatedAt())
                .build();
    }

    private String resolveContentAuthorName(GroupPost post, GroupChatMessage message, GroupPostComment comment) {
        if (comment != null && comment.getAuthor() != null) {
            return comment.getAuthor().getFullName();
        }
        if (message != null && message.getSender() != null) {
            return message.getSender().getFullName();
        }
        if (post != null && post.getAuthor() != null) {
            return post.getAuthor().getFullName();
        }
        return null;
    }

    private ReportStatus parseStatus(String rawStatus) {
        try {
            return ReportStatus.valueOf(rawStatus == null ? "PENDING" : rawStatus.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("Trạng thái báo cáo không hợp lệ");
        }
    }
}
