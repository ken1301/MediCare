package com.medicare.backend.features.community;

import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.AuthProvider;
import com.medicare.backend.features.auth.enums.Gender;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.auth.repository.UserRepository;
import com.medicare.backend.features.community.dto.request.ReportPostRequest;
import com.medicare.backend.features.community.entity.ChatGroup;
import com.medicare.backend.features.community.entity.GroupPost;
import com.medicare.backend.features.community.entity.GroupPostComment;
import com.medicare.backend.features.community.entity.ReportTicket;
import com.medicare.backend.features.community.entity.UserGroupMembership;
import com.medicare.backend.features.community.enums.GroupRole;
import com.medicare.backend.features.community.enums.PostStatus;
import com.medicare.backend.features.community.repository.ChatGroupRepository;
import com.medicare.backend.features.community.repository.GroupPostRepository;
import com.medicare.backend.features.community.repository.GroupPostCommentRepository;
import com.medicare.backend.features.community.repository.ReportTicketRepository;
import com.medicare.backend.features.community.repository.UserGroupMembershipRepository;
import com.medicare.backend.features.community.service.CommunityKnowledgeService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(properties = {
        "spring.datasource.url=${test.datasource.url:jdbc:h2:mem:community-report-concurrency;MODE=PostgreSQL;DB_CLOSE_DELAY=-1}",
        "spring.datasource.driver-class-name=${test.datasource.driver:org.h2.Driver}",
        "spring.datasource.username=${test.datasource.username:sa}",
        "spring.datasource.password=${test.datasource.password:}",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.database-platform=${test.jpa.database-platform:org.hibernate.dialect.H2Dialect}",
        "spring.jpa.properties.hibernate.dialect=${test.hibernate.dialect:org.hibernate.dialect.H2Dialect}",
        "spring.flyway.enabled=false",
        "spring.data.redis.repositories.enabled=false",
        "spring.cache.type=none",
        "app.jwt.secret=test-secret-that-is-long-enough-for-hmac-signing"
})
class CommunityReportConcurrencyIntegrationTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ChatGroupRepository chatGroupRepository;

    @Autowired
    private UserGroupMembershipRepository membershipRepository;

    @Autowired
    private GroupPostRepository groupPostRepository;

    @Autowired
    private GroupPostCommentRepository groupPostCommentRepository;

    @Autowired
    private ReportTicketRepository reportTicketRepository;

    @Autowired
    private CommunityKnowledgeService communityKnowledgeService;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void concurrentReportsBySameMemberCreateOnePendingTicket() throws Exception {
        User reporter = userRepository.saveAndFlush(user(
                "community-report-race@example.com", "Community report race member"));
        ChatGroup group = chatGroupRepository.saveAndFlush(ChatGroup.builder()
                .name("Community report race group")
                .description("Concurrency fixture")
                .category("general")
                .isPrivate(false)
                .isFrozen(false)
                .build());
        membershipRepository.saveAndFlush(UserGroupMembership.builder()
                .user(reporter)
                .group(group)
                .groupRole(GroupRole.MEMBER)
                .build());
        GroupPost post = groupPostRepository.saveAndFlush(GroupPost.builder()
                .chatGroup(group)
                .author(reporter)
                .title("Report race post")
                .content("Approved content for duplicate report test")
                .status(PostStatus.APPROVED)
                .build());

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<String> first = executor.submit(() -> reportInTransaction(
                    reporter, post.getId(), "first report", ready, start));
            Future<String> second = executor.submit(() -> reportInTransaction(
                    reporter, post.getId(), "second report", ready, start));

            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();

            List<String> outcomes = List.of(
                    first.get(20, TimeUnit.SECONDS),
                    second.get(20, TimeUnit.SECONDS));
            assertEquals(1, outcomes.stream().filter("CREATED"::equals).count());
            assertEquals(1, outcomes.stream().filter("DUPLICATE"::equals).count());
        } finally {
            start.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS));
            SecurityContextHolder.clearContext();
        }

        List<ReportTicket> reports = reportTicketRepository.findAllByReportedPostId(post.getId());
        assertEquals(1, reports.size());
        assertEquals(reporter.getId(), reports.get(0).getReporter().getId());
    }

    @Test
    void concurrentReportsBySameMemberCreateOnePendingCommentTicket() throws Exception {
        User reporter = userRepository.saveAndFlush(user(
                "community-comment-report-race@example.com", "Community comment report race member"));
        ChatGroup group = chatGroupRepository.saveAndFlush(ChatGroup.builder()
                .name("Community comment report race group")
                .description("Comment concurrency fixture")
                .category("general")
                .isPrivate(false)
                .isFrozen(false)
                .build());
        membershipRepository.saveAndFlush(UserGroupMembership.builder()
                .user(reporter)
                .group(group)
                .groupRole(GroupRole.MEMBER)
                .build());
        GroupPost post = groupPostRepository.saveAndFlush(GroupPost.builder()
                .chatGroup(group)
                .author(reporter)
                .title("Comment report race post")
                .content("Approved content for duplicate comment report test")
                .status(PostStatus.APPROVED)
                .build());
        GroupPostComment comment = groupPostCommentRepository.saveAndFlush(GroupPostComment.builder()
                .groupPost(post)
                .author(reporter)
                .content("Comment to report")
                .build());

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<String> first = executor.submit(() -> reportCommentInTransaction(
                    reporter, comment.getId(), "first comment report", ready, start));
            Future<String> second = executor.submit(() -> reportCommentInTransaction(
                    reporter, comment.getId(), "second comment report", ready, start));

            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();

            List<String> outcomes = List.of(
                    first.get(20, TimeUnit.SECONDS),
                    second.get(20, TimeUnit.SECONDS));
            assertEquals(1, outcomes.stream().filter("CREATED"::equals).count());
            assertEquals(1, outcomes.stream().filter("DUPLICATE"::equals).count());
        } finally {
            start.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS));
            SecurityContextHolder.clearContext();
        }

        List<ReportTicket> reports = reportTicketRepository.findAllByReportedCommentId(comment.getId());
        assertEquals(1, reports.size());
        assertEquals(reporter.getId(), reports.get(0).getReporter().getId());
    }

    private String reportInTransaction(
            User reporter,
            Long postId,
            String reason,
            CountDownLatch ready,
            CountDownLatch start
    ) {
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(reporter.getEmail(), "integration-test", List.of()));
        ready.countDown();
        try {
            assertTrue(start.await(10, TimeUnit.SECONDS));
            new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                ReportPostRequest request = new ReportPostRequest();
                request.setReason(reason);
                communityKnowledgeService.reportPost(postId, request);
            });
            return "CREATED";
        } catch (BadRequestException exception) {
            assertEquals("Bạn đã báo cáo bài viết này", exception.getMessage());
            return "DUPLICATE";
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Concurrency test interrupted", exception);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private String reportCommentInTransaction(
            User reporter,
            Long commentId,
            String reason,
            CountDownLatch ready,
            CountDownLatch start
    ) {
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(reporter.getEmail(), "integration-test", List.of()));
        ready.countDown();
        try {
            assertTrue(start.await(10, TimeUnit.SECONDS));
            new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                ReportPostRequest request = new ReportPostRequest();
                request.setReason(reason);
                communityKnowledgeService.reportComment(commentId, request);
            });
            return "CREATED";
        } catch (BadRequestException exception) {
            assertEquals("Bạn đã báo cáo bình luận này", exception.getMessage());
            return "DUPLICATE";
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Concurrency test interrupted", exception);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private static User user(String email, String fullName) {
        return User.builder()
                .email(email)
                .passwordHash("test-hash")
                .fullName(fullName)
                .gender(Gender.OTHER)
                .role(Role.USER)
                .authProvider(AuthProvider.LOCAL)
                .isVerified(true)
                .isActive(true)
                .build();
    }
}
