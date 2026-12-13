package com.medicare.backend.features.community.repository;

import com.medicare.backend.features.community.entity.ReportTicket;
import com.medicare.backend.features.community.enums.ReportStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ReportTicketRepository extends JpaRepository<ReportTicket, Long> {
    @EntityGraph(attributePaths = {
            "reporter", 
            "reportedPost", 
            "reportedPost.author", 
            "reportedChatMessage", 
            "reportedChatMessage.sender",
            "reportedComment",
            "reportedComment.author",
            "reportedArticle",
            "reportedArticle.author",
            "reportedArticleComment",
            "reportedArticleComment.author",
            "reportedArticleComment.article",
            "resolvedBy"
    })
    Page<ReportTicket> findAllByStatusOrderByCreatedAtDescIdDesc(ReportStatus status, Pageable pageable);
    List<ReportTicket> findAllByReportedPostId(Long reportedPostId);
    List<ReportTicket> findAllByReportedChatMessageId(Long reportedChatMessageId);
    List<ReportTicket> findAllByReportedCommentId(Long reportedCommentId);
    List<ReportTicket> findAllByReportedCommentIdIn(java.util.Collection<Long> reportedCommentIds);
    boolean existsByReporterIdAndReportedPostIdAndStatus(Long reporterId, Long reportedPostId, ReportStatus status);
    boolean existsByReporterIdAndReportedChatMessageIdAndStatus(Long reporterId, Long reportedChatMessageId, ReportStatus status);
    boolean existsByReporterIdAndReportedCommentIdAndStatus(Long reporterId, Long reportedCommentId, ReportStatus status);
    boolean existsByReporterIdAndReportedArticleIdAndStatus(Long reporterId, Long reportedArticleId, ReportStatus status);
    boolean existsByReporterIdAndReportedArticleCommentIdAndStatus(Long reporterId, Long reportedArticleCommentId, ReportStatus status);
    List<ReportTicket> findAllByReportedArticleIdAndStatus(Long reportedArticleId, ReportStatus status);
    List<ReportTicket> findAllByReportedArticleCommentIdInAndStatus(java.util.Collection<Long> reportedArticleCommentIds, ReportStatus status);
    long countByStatus(ReportStatus status);
    boolean existsByReportedPostIdAndStatus(Long reportedPostId, ReportStatus status);
    void deleteAllByReportedPostId(Long reportedPostId);
}
