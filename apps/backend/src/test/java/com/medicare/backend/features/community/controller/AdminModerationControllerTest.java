package com.medicare.backend.features.community.controller;

import com.medicare.backend.core.api.ApiResponse;
import com.medicare.backend.core.api.PageResponse;
import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.chat.repository.GroupChatMessageRepository;
import com.medicare.backend.features.community.entity.GroupPostComment;
import com.medicare.backend.features.community.entity.GroupPost;
import com.medicare.backend.features.community.entity.ReportTicket;
import com.medicare.backend.features.community.dto.response.AdminReportSummaryResponse;
import com.medicare.backend.features.community.enums.ReportStatus;
import com.medicare.backend.features.community.repository.ArticleCommentRepository;
import com.medicare.backend.features.community.repository.GroupPostCommentRepository;
import com.medicare.backend.features.community.repository.ReportTicketRepository;
import com.medicare.backend.features.community.service.CommunityKnowledgeService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminModerationControllerTest {

    @Mock private ReportTicketRepository reportTicketRepository;
    @Mock private ArticleCommentRepository articleCommentRepository;
    @Mock private GroupChatMessageRepository groupChatMessageRepository;
    @Mock private CommunityKnowledgeService communityKnowledgeService;
    @Mock private GroupPostCommentRepository groupPostCommentRepository;

    @InjectMocks
    private AdminModerationController controller;

    @Test
    void getReports_rejectsNegativePage() {
        assertThatThrownBy(() -> controller.getReports("PENDING", -1, 20))
                .isInstanceOf(BadRequestException.class);

        verifyNoInteractions(reportTicketRepository);
    }

    @Test
    void getReports_rejectsZeroOrOversizedPage() {
        assertThatThrownBy(() -> controller.getReports("PENDING", 0, 0))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> controller.getReports("PENDING", 0, 101))
                .isInstanceOf(BadRequestException.class);

        verifyNoInteractions(reportTicketRepository);
    }

    @Test
    void getReports_rejectsUnknownStatusInsteadOfSilentlyUsingPending() {
        assertThatThrownBy(() -> controller.getReports("WAITING_FOR_REVIEW", 0, 20))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Trạng thái báo cáo không hợp lệ");

        verifyNoInteractions(reportTicketRepository);
    }

    @Test
    void getReportsPage_preservesPaginationMetadata() {
        ReportTicket report = ReportTicket.builder()
                .status(ReportStatus.PENDING)
                .reason("spam")
                .build();
        report.setId(7L);
        report.setCreatedAt(Instant.parse("2026-01-01T00:00:00Z"));
        when(reportTicketRepository.findAllByStatusOrderByCreatedAtDescIdDesc(
                org.mockito.ArgumentMatchers.eq(ReportStatus.PENDING),
                org.mockito.ArgumentMatchers.any()))
                .thenReturn(new PageImpl<>(java.util.List.of(report), PageRequest.of(1, 2), 5));

        ApiResponse<PageResponse<AdminReportSummaryResponse>> response =
                controller.getReportsPage("PENDING", PageRequest.of(1, 2));

        assertThat(response.getData().getPage()).isEqualTo(1);
        assertThat(response.getData().getSize()).isEqualTo(2);
        assertThat(response.getData().getTotalElements()).isEqualTo(5);
        assertThat(response.getData().getTotalPages()).isEqualTo(3);
        assertThat(response.getData().getContent()).hasSize(1);
    }

    @Test
    void reportHistoryRetainsTargetAndMarksRemovedGroupPostsAndComments() {
        User author = User.builder().fullName("Synthetic Author").build();
        User moderator = User.builder().fullName("Synthetic Moderator").build();
        moderator.setId(9L);
        Instant removedAt = Instant.parse("2026-01-02T03:04:05Z");
        GroupPost post = GroupPost.builder()
                .author(author)
                .title("Synthetic post")
                .content("Synthetic post preview")
                .deletedAt(removedAt)
                .build();
        post.setId(81L);
        GroupPostComment comment = GroupPostComment.builder()
                .groupPost(post)
                .author(author)
                .content("Synthetic comment preview")
                .deletedAt(removedAt)
                .build();
        comment.setId(82L);
        ReportTicket postReport = ReportTicket.builder()
                .reportedPost(post)
                .reason("Synthetic report")
                .status(ReportStatus.RESOLVED)
                .resolvedBy(moderator)
                .resolvedAt(removedAt)
                .build();
        ReportTicket commentReport = ReportTicket.builder()
                .reportedComment(comment)
                .reason("Synthetic report")
                .status(ReportStatus.RESOLVED)
                .resolvedBy(moderator)
                .resolvedAt(removedAt)
                .build();
        when(reportTicketRepository.findAllByStatusOrderByCreatedAtDescIdDesc(
                org.mockito.ArgumentMatchers.eq(ReportStatus.RESOLVED),
                org.mockito.ArgumentMatchers.any()))
                .thenReturn(new PageImpl<>(java.util.List.of(postReport, commentReport)));

        ApiResponse<java.util.List<AdminReportSummaryResponse>> response =
                controller.getReports("RESOLVED", 0, 20);

        assertThat(response.getData()).hasSize(2);
        assertThat(response.getData().get(0).getPostId()).isEqualTo(81L);
        assertThat(response.getData().get(0).getPreviewText()).isEqualTo("Synthetic post preview");
        assertThat(response.getData().get(0).isContentRemoved()).isTrue();
        assertThat(response.getData().get(0).getResolvedById()).isEqualTo(9L);
        assertThat(response.getData().get(0).getResolvedByName()).isEqualTo("Synthetic Moderator");
        assertThat(response.getData().get(0).getResolvedAt()).isEqualTo(removedAt);
        assertThat(response.getData().get(1).getCommentId()).isEqualTo(82L);
        assertThat(response.getData().get(1).getPreviewText()).isEqualTo("Synthetic comment preview");
        assertThat(response.getData().get(1).isContentRemoved()).isTrue();
        assertThat(response.getData().get(1).getResolvedById()).isEqualTo(9L);
        assertThat(response.getData().get(1).getResolvedAt()).isEqualTo(removedAt);
    }

    @Test
    void deletePost_delegatesToCommunityKnowledgeService() {
        Long postId = 100L;

        ApiResponse<Void> response = controller.deletePost(postId);

        verify(communityKnowledgeService).deleteGroupPost(postId);
        assertThat(response.getMessage()).isEqualTo("Đã xóa bài viết vi phạm");
        verifyNoInteractions(reportTicketRepository, articleCommentRepository, groupChatMessageRepository, groupPostCommentRepository);
    }

    @Test
    void deleteGroupPostComment_softDeletesAndRecordsAdmin() {
        User admin = User.builder().fullName("Admin").build();
        GroupPostComment comment = GroupPostComment.builder().content("unsafe").build();
        when(groupPostCommentRepository.findById(42L)).thenReturn(Optional.of(comment));

        controller.deleteGroupPostComment(42L, admin);

        assertThat(comment.getDeletedAt()).isNotNull();
        assertThat(comment.getDeletedAt()).isBeforeOrEqualTo(Instant.now());
        assertThat(comment.getDeletedBy()).isSameAs(admin);
        assertThat(comment.getContent()).isEqualTo("unsafe");
        verify(groupPostCommentRepository).save(comment);
    }

    @Test
    void deleteGroupPostComment_isIdempotentAfterExistingTombstone() {
        User firstAdmin = User.builder().fullName("First admin").build();
        User secondAdmin = User.builder().fullName("Second admin").build();
        Instant deletedAt = Instant.parse("2026-01-01T00:00:00Z");
        GroupPostComment comment = GroupPostComment.builder()
                .content("unsafe")
                .deletedBy(firstAdmin)
                .deletedAt(deletedAt)
                .build();
        when(groupPostCommentRepository.findById(42L)).thenReturn(Optional.of(comment));

        controller.deleteGroupPostComment(42L, secondAdmin);

        assertThat(comment.getDeletedAt()).isEqualTo(deletedAt);
        assertThat(comment.getDeletedBy()).isSameAs(firstAdmin);
        verify(groupPostCommentRepository, org.mockito.Mockito.never()).save(comment);
        verify(groupPostCommentRepository, org.mockito.Mockito.never()).delete(comment);
    }

    @Test
    void deleteGroupPostComment_resolvesLinkedPendingReportsAndRetainsAuditTarget() {
        User admin = User.builder().fullName("Admin").build();
        GroupPostComment comment = GroupPostComment.builder().content("unsafe").build();
        ReportTicket report = ReportTicket.builder()
                .reportedComment(comment)
                .status(ReportStatus.PENDING)
                .build();
        when(groupPostCommentRepository.findById(42L)).thenReturn(Optional.of(comment));
        when(reportTicketRepository.findAllByReportedCommentId(42L)).thenReturn(java.util.List.of(report));

        controller.deleteGroupPostComment(42L, admin);

        assertThat(report.getStatus()).isEqualTo(ReportStatus.RESOLVED);
        assertThat(report.getResolvedBy()).isSameAs(admin);
        assertThat(report.getResolvedAt()).isNotNull();
        assertThat(report.getReportedComment()).isSameAs(comment);
        verify(reportTicketRepository).save(report);
    }

    @Test
    void deleteMessage_resolvesPendingReportsBeforeRemovingForeignKeyTarget() {
        User admin = User.builder().fullName("Admin").build();
        com.medicare.backend.features.chat.entity.GroupChatMessage message =
                com.medicare.backend.features.chat.entity.GroupChatMessage.builder().content("unsafe").build();
        ReportTicket report = ReportTicket.builder()
                .reportedChatMessage(message)
                .status(ReportStatus.PENDING)
                .build();
        when(groupChatMessageRepository.findById(42L)).thenReturn(Optional.of(message));
        when(reportTicketRepository.findAllByReportedChatMessageId(42L)).thenReturn(java.util.List.of(report));

        controller.deleteMessage(42L, admin);

        assertThat(report.getStatus()).isEqualTo(ReportStatus.RESOLVED);
        assertThat(report.getResolvedBy()).isSameAs(admin);
        assertThat(report.getResolvedAt()).isNotNull();
        assertThat(report.getReportedChatMessage()).isNull();
        verify(reportTicketRepository).save(report);
        verify(groupChatMessageRepository).delete(message);
    }

    @Test
    void deleteMessage_preservesAlreadyProcessedReportState() {
        User admin = User.builder().fullName("Admin").build();
        com.medicare.backend.features.chat.entity.GroupChatMessage message =
                com.medicare.backend.features.chat.entity.GroupChatMessage.builder().content("unsafe").build();
        Instant resolvedAt = Instant.parse("2026-01-01T00:00:00Z");
        User originalAdmin = User.builder().fullName("Original admin").build();
        ReportTicket report = ReportTicket.builder()
                .reportedChatMessage(message)
                .status(ReportStatus.DISMISSED)
                .resolvedBy(originalAdmin)
                .resolvedAt(resolvedAt)
                .build();
        when(groupChatMessageRepository.findById(42L)).thenReturn(Optional.of(message));
        when(reportTicketRepository.findAllByReportedChatMessageId(42L)).thenReturn(java.util.List.of(report));

        controller.deleteMessage(42L, admin);

        assertThat(report.getStatus()).isEqualTo(ReportStatus.DISMISSED);
        assertThat(report.getResolvedBy()).isSameAs(originalAdmin);
        assertThat(report.getResolvedAt()).isEqualTo(resolvedAt);
        assertThat(report.getReportedChatMessage()).isNull();
        verify(reportTicketRepository).save(report);
        verify(groupChatMessageRepository).delete(message);
    }

    @Test
    void dismissReport_rejectsAlreadyProcessedReportWithoutMutation() {
        ReportTicket report = ReportTicket.builder()
                .status(ReportStatus.RESOLVED)
                .reason("spam")
                .build();
        when(reportTicketRepository.findById(7L)).thenReturn(Optional.of(report));

        assertThatThrownBy(() -> controller.dismissReport(7L, User.builder().fullName("Admin").build()))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Báo cáo đã được xử lý");

        assertThat(report.getStatus()).isEqualTo(ReportStatus.RESOLVED);
        verify(reportTicketRepository, org.mockito.Mockito.never()).save(report);
    }
}
