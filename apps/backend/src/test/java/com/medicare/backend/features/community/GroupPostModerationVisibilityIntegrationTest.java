package com.medicare.backend.features.community;

import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.community.entity.ChatGroup;
import com.medicare.backend.features.community.entity.GroupPost;
import com.medicare.backend.features.community.entity.GroupPostComment;
import com.medicare.backend.features.community.entity.ReportTicket;
import com.medicare.backend.features.community.enums.PostStatus;
import com.medicare.backend.features.community.enums.ReportStatus;
import com.medicare.backend.features.community.repository.GroupPostCommentRepository;
import com.medicare.backend.features.community.repository.GroupPostRepository;
import com.medicare.backend.features.community.repository.ReportTicketRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "spring.datasource.url=${test.datasource.url:jdbc:h2:mem:community-post-moderation;MODE=PostgreSQL;DB_CLOSE_DELAY=-1}",
        "spring.datasource.driver-class-name=${test.datasource.driver:org.h2.Driver}",
        "spring.datasource.username=${test.datasource.username:sa}",
        "spring.datasource.password=${test.datasource.password:}",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.database-platform=${test.jpa.database-platform:org.hibernate.dialect.H2Dialect}",
        "spring.jpa.properties.hibernate.dialect=${test.hibernate.dialect:org.hibernate.dialect.H2Dialect}",
        "spring.flyway.enabled=false",
        "spring.data.redis.repositories.enabled=false",
        "app.jwt.secret=test-secret-that-is-long-enough-for-hmac-signing"
})
class GroupPostModerationVisibilityIntegrationTest {

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private GroupPostRepository groupPostRepository;

    @Autowired
    private GroupPostCommentRepository groupPostCommentRepository;

    @Autowired
    private ReportTicketRepository reportTicketRepository;

    @Test
    @Transactional
    void removedPostAndCommentAreHiddenFromReaderQueriesButRemainInReportHistory() {
        User author = persistUser("community-post-author@example.com", Role.USER);
        User moderator = persistUser("community-post-moderator@example.com", Role.ADMIN);
        ChatGroup group = ChatGroup.builder()
                .name("Synthetic moderation group")
                .isPrivate(false)
                .build();
        entityManager.persist(group);

        GroupPost visiblePost = persistPost(group, author, "Visible post", null, null);
        GroupPost removedPost = persistPost(group, author, "Removed post", Instant.parse("2026-01-02T03:04:05Z"), moderator);
        GroupPostComment visibleComment = persistComment(visiblePost, author, "Visible comment", null, null);
        GroupPostComment removedComment = persistComment(visiblePost, author, "Removed comment",
                Instant.parse("2026-01-02T03:04:05Z"), moderator);
        ReportTicket postReport = persistReport(removedPost, null, author, moderator);
        ReportTicket commentReport = persistReport(null, removedComment, author, moderator);
        entityManager.flush();
        entityManager.clear();

        Page<GroupPost> publicFeed = groupPostRepository.findAllByChatGroupIdAndStatusOrderByCreatedAtDesc(
                group.getId(), PostStatus.APPROVED, PageRequest.of(0, 20));
        Page<GroupPost> authorPosts = groupPostRepository.findAllByChatGroupIdAndAuthorIdOrderByCreatedAtDesc(
                group.getId(), author.getId(), PageRequest.of(0, 20));
        List<GroupPost> latestVisible = groupPostRepository.findLatestByChatGroupIdIn(
                List.of(group.getId()), PostStatus.APPROVED);
        Page<GroupPostComment> publicComments = groupPostCommentRepository.findByGroupPostIdOrderByCreatedAtDesc(
                visiblePost.getId(), PageRequest.of(0, 20));
        Page<ReportTicket> reportHistory = reportTicketRepository.findAllByStatusOrderByCreatedAtDescIdDesc(
                ReportStatus.RESOLVED, PageRequest.of(0, 20));
        ReportTicket retainedPostReport = reportTicketRepository.findById(postReport.getId()).orElseThrow();
        ReportTicket retainedCommentReport = reportTicketRepository.findById(commentReport.getId()).orElseThrow();

        assertThat(publicFeed.getContent()).extracting(GroupPost::getTitle).containsExactly("Visible post");
        assertThat(publicFeed.getTotalElements()).isEqualTo(1);
        assertThat(authorPosts.getContent()).extracting(GroupPost::getTitle).containsExactly("Visible post");
        assertThat(latestVisible).extracting(GroupPost::getTitle).containsExactly("Visible post");
        assertThat(publicComments.getContent()).extracting(GroupPostComment::getContent)
                .containsExactly("Visible comment");
        assertThat(retainedPostReport.getReportedPost().getId()).isEqualTo(removedPost.getId());
        assertThat(retainedPostReport.getStatus()).isEqualTo(ReportStatus.RESOLVED);
        assertThat(retainedCommentReport.getReportedComment().getId()).isEqualTo(removedComment.getId());
        assertThat(retainedCommentReport.getStatus()).isEqualTo(ReportStatus.RESOLVED);
        assertThat(reportHistory.getContent()).hasSize(2)
                .allSatisfy(ticket -> assertThat(ticket.getResolvedBy().getFullName())
                        .isEqualTo("community-post-moderator@example.com"));
    }

    private User persistUser(String email, Role role) {
        User user = User.builder()
                .email(email)
                .fullName(email)
                .role(role)
                .build();
        entityManager.persist(user);
        return user;
    }

    private GroupPost persistPost(ChatGroup group, User author, String title, Instant deletedAt, User deletedBy) {
        GroupPost post = GroupPost.builder()
                .chatGroup(group)
                .author(author)
                .title(title)
                .content(title + " synthetic body")
                .status(PostStatus.APPROVED)
                .deletedAt(deletedAt)
                .deletedBy(deletedBy)
                .build();
        entityManager.persist(post);
        return post;
    }

    private GroupPostComment persistComment(
            GroupPost post, User author, String content, Instant deletedAt, User deletedBy) {
        GroupPostComment comment = GroupPostComment.builder()
                .groupPost(post)
                .author(author)
                .content(content)
                .deletedAt(deletedAt)
                .deletedBy(deletedBy)
                .build();
        entityManager.persist(comment);
        return comment;
    }

    private ReportTicket persistReport(GroupPost post, GroupPostComment comment, User reporter, User resolver) {
        ReportTicket ticket = ReportTicket.builder()
                .reportedPost(post)
                .reportedComment(comment)
                .reporter(reporter)
                .reason("Synthetic moderation report")
                .status(ReportStatus.RESOLVED)
                .resolvedBy(resolver)
                .resolvedAt(Instant.parse("2026-01-02T03:04:05Z"))
                .build();
        entityManager.persist(ticket);
        return ticket;
    }
}
