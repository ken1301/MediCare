package com.medicare.backend.features.community;

import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.community.entity.ChatGroup;
import com.medicare.backend.features.community.entity.UserGroupMembership;
import com.medicare.backend.features.community.enums.GroupRole;
import com.medicare.backend.features.community.repository.ChatGroupRepository;
import com.medicare.backend.features.community.repository.UserGroupMembershipRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "spring.datasource.url=${test.datasource.url:jdbc:h2:mem:community-group-pagination;MODE=PostgreSQL;DB_CLOSE_DELAY=-1}",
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
class CommunityGroupPaginationIntegrationTest {

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private ChatGroupRepository chatGroupRepository;

    @Autowired
    private UserGroupMembershipRepository membershipRepository;

    @Test
    @Transactional
    void visibleAndDiscoverableQueriesPageAtDatabaseBoundary() {
        User viewer = User.builder()
                .email("community-pagination-viewer@example.com")
                .fullName("Community Pagination Viewer")
                .role(Role.USER)
                .build();
        entityManager.persist(viewer);

        for (int index = 1; index <= 3; index++) {
            entityManager.persist(ChatGroup.builder()
                    .name("Public group " + index)
                    .isPrivate(false)
                    .build());
        }

        ChatGroup joinedPrivate = ChatGroup.builder()
                .name("Joined private group")
                .isPrivate(true)
                .build();
        ChatGroup hiddenPrivate = ChatGroup.builder()
                .name("Hidden private group")
                .isPrivate(true)
                .build();
        entityManager.persist(joinedPrivate);
        entityManager.persist(hiddenPrivate);
        entityManager.persist(UserGroupMembership.builder()
                .user(viewer)
                .group(joinedPrivate)
                .groupRole(GroupRole.MEMBER)
                .build());
        entityManager.flush();
        entityManager.clear();

        Sort stableNameOrder = Sort.by(Sort.Order.asc("name"), Sort.Order.asc("id"));
        Page<ChatGroup> visiblePage = chatGroupRepository.searchVisibleGroups(
                null,
                null,
                viewer.getId(),
                false,
                PageRequest.of(0, 2, stableNameOrder)
        );
        Page<ChatGroup> discoverablePage = chatGroupRepository.searchDiscoverableGroups(
                null,
                viewer.getId(),
                PageRequest.of(0, 10, stableNameOrder)
        );

        assertThat(visiblePage.getContent()).hasSize(2);
        assertThat(visiblePage.getTotalElements()).isEqualTo(4);
        assertThat(visiblePage.getTotalPages()).isEqualTo(2);
        assertThat(visiblePage.getContent())
                .extracting(ChatGroup::getName)
                .doesNotContain("Hidden private group");

        assertThat(discoverablePage.getContent())
                .extracting(ChatGroup::getName)
                .containsExactly("Public group 1", "Public group 2", "Public group 3");
        assertThat(discoverablePage.getContent())
                .extracting(ChatGroup::getName)
                .doesNotContain("Joined private group", "Hidden private group");
    }
}
