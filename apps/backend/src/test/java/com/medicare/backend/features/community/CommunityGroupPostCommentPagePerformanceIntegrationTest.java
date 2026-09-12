package com.medicare.backend.features.community;

import com.medicare.backend.core.api.PageResponse;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.AuthProvider;
import com.medicare.backend.features.auth.enums.Gender;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.community.dto.response.GroupPostCommentResponse;
import com.medicare.backend.features.community.entity.ChatGroup;
import com.medicare.backend.features.community.entity.GroupPost;
import com.medicare.backend.features.community.entity.GroupPostComment;
import com.medicare.backend.features.community.entity.UserGroupMembership;
import com.medicare.backend.features.community.enums.GroupRole;
import com.medicare.backend.features.community.enums.PostStatus;
import com.medicare.backend.features.community.repository.ChatGroupRepository;
import com.medicare.backend.features.community.repository.GroupPostRepository;
import com.medicare.backend.features.community.service.CommunityKnowledgeService;
import jakarta.persistence.EntityManager;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "spring.datasource.url=${test.datasource.url:jdbc:h2:mem:community-comment-performance;MODE=PostgreSQL;DB_CLOSE_DELAY=-1}",
        "spring.datasource.driver-class-name=${test.datasource.driver:org.h2.Driver}",
        "spring.datasource.username=${test.datasource.username:sa}",
        "spring.datasource.password=${test.datasource.password:}",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.database-platform=${test.jpa.database-platform:org.hibernate.dialect.H2Dialect}",
        "spring.jpa.properties.hibernate.dialect=${test.hibernate.dialect:org.hibernate.dialect.H2Dialect}",
        "spring.jpa.properties.hibernate.generate_statistics=true",
        "spring.flyway.enabled=false",
        "spring.data.redis.repositories.enabled=false",
        "spring.cache.type=none",
        "app.jwt.secret=test-secret-that-is-long-enough-for-hmac-signing"
})
class CommunityGroupPostCommentPagePerformanceIntegrationTest {

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private SessionFactory sessionFactory;

    @Autowired
    private ChatGroupRepository chatGroupRepository;

    @Autowired
    private GroupPostRepository groupPostRepository;

    @Autowired
    private CommunityKnowledgeService communityKnowledgeService;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @Transactional
    void groupPostCommentPageBoundsRowsAndUsesFetchSafeQueries() {
        User member = user("community-comment-performance@example.com", "Community comment performance member");
        entityManager.persist(member);

        ChatGroup group = chatGroupRepository.save(ChatGroup.builder()
                .name("Community comment performance group")
                .description("Query budget fixture")
                .category("general")
                .isPrivate(false)
                .isFrozen(false)
                .build());
        GroupPost post = groupPostRepository.save(GroupPost.builder()
                .chatGroup(group)
                .author(member)
                .title("Query budget post")
                .content("Query budget post content")
                .status(PostStatus.APPROVED)
                .build());
        entityManager.persist(UserGroupMembership.builder()
                .user(member)
                .group(group)
                .groupRole(GroupRole.MEMBER)
                .build());

        for (int index = 0; index < 205; index++) {
            entityManager.persist(GroupPostComment.builder()
                    .groupPost(post)
                    .author(member)
                    .content("Synthetic comment " + index)
                    .build());
        }
        entityManager.flush();
        entityManager.clear();

        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(member, "integration-test", java.util.List.of()));
        Statistics statistics = sessionFactory.getStatistics();
        statistics.clear();

        PageResponse<GroupPostCommentResponse> page = communityKnowledgeService.getGroupPostComments(
                post.getId(), PageRequest.of(0, 200));

        assertThat(page.getContent()).hasSize(200);
        assertThat(page.getTotalElements()).isEqualTo(205);
        assertThat(page.getTotalPages()).isEqualTo(2);
        assertThat(page.getContent().get(0).getAuthorName()).isEqualTo(member.getFullName());
        assertThat(statistics.getQueryExecutionCount())
                .as("post lookup, membership authorization, comment content/count with fetched authors")
                .isLessThanOrEqualTo(5);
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
