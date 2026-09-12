package com.medicare.backend.features.community;

import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.config.security.JwtService;
import com.medicare.backend.features.community.entity.ChatGroup;
import com.medicare.backend.features.community.entity.UserGroupMembership;
import com.medicare.backend.features.community.enums.GroupRole;
import com.medicare.backend.features.community.repository.UserGroupMembershipRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=${test.datasource.url:jdbc:h2:mem:community-member-pagination;MODE=PostgreSQL;DB_CLOSE_DELAY=-1}",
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
@AutoConfigureMockMvc
class CommunityGroupMemberPaginationIntegrationTest {

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private UserGroupMembershipRepository membershipRepository;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private MockMvc mockMvc;

    @Test
    @Transactional
    void memberDirectoryPaginatesAndOrdersByBusinessRoleAtDatabaseBoundary() {
        User host = persistUser("member-host@example.com", "Host Alpha");
        User moderator = persistUser("member-moderator@example.com", "Moderator Beta");
        User member = persistUser("member-user@example.com", "Member Gamma");
        ChatGroup group = ChatGroup.builder()
                .name("Pagination group")
                .isPrivate(false)
                .build();
        entityManager.persist(group);
        entityManager.persist(UserGroupMembership.builder()
                .group(group)
                .user(member)
                .groupRole(GroupRole.MEMBER)
                .build());
        entityManager.persist(UserGroupMembership.builder()
                .group(group)
                .user(host)
                .groupRole(GroupRole.HOST)
                .build());
        entityManager.persist(UserGroupMembership.builder()
                .group(group)
                .user(moderator)
                .groupRole(GroupRole.MODERATOR)
                .build());
        entityManager.flush();
        entityManager.clear();

        Page<UserGroupMembership> firstPage = membershipRepository.searchMembersByGroupId(
                group.getId(),
                null,
                PageRequest.of(0, 2)
        );
        Page<UserGroupMembership> filteredPage = membershipRepository.searchMembersByGroupId(
                group.getId(),
                "gamma",
                PageRequest.of(0, 30)
        );

        assertThat(firstPage.getContent())
                .extracting(membership -> membership.getUser().getFullName())
                .containsExactly("Host Alpha", "Moderator Beta");
        assertThat(firstPage.getTotalElements()).isEqualTo(3);
        assertThat(firstPage.getTotalPages()).isEqualTo(2);
        assertThat(filteredPage.getContent())
                .extracting(membership -> membership.getUser().getFullName())
                .containsExactly("Member Gamma");
        assertThat(filteredPage.getTotalElements()).isEqualTo(1);
    }

    @Test
    @Transactional
    void pagedMemberDirectoryRouteReturnsAuthorizedPage() throws Exception {
        User viewer = persistUser("member-route-viewer@example.com", "Route Viewer");
        User host = persistUser("member-route-host@example.com", "Route Host");
        User outsider = persistUser("member-route-outsider@example.com", "Route Outsider");
        ChatGroup group = ChatGroup.builder()
                .name("Member route group")
                .isPrivate(false)
                .build();
        entityManager.persist(group);
        entityManager.persist(UserGroupMembership.builder()
                .group(group)
                .user(viewer)
                .groupRole(GroupRole.MEMBER)
                .build());
        entityManager.persist(UserGroupMembership.builder()
                .group(group)
                .user(host)
                .groupRole(GroupRole.HOST)
                .build());
        entityManager.flush();

        mockMvc.perform(get("/communities/v2/{groupId}/members", group.getId())
                        .param("page", "0")
                        .param("size", "1")
                        .header("Authorization", "Bearer " + jwtService.generateToken(viewer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.totalElements").value(2))
                .andExpect(jsonPath("$.data.totalPages").value(2))
                .andExpect(jsonPath("$.data.content[0].role").value("HOST"))
                .andExpect(jsonPath("$.data.content[0].email").doesNotExist());

        mockMvc.perform(get("/communities/v2/{groupId}/members", group.getId())
                        .header("Authorization", "Bearer " + jwtService.generateToken(outsider)))
                .andExpect(status().isForbidden());
    }

    private User persistUser(String email, String fullName) {
        User user = User.builder()
                .email(email)
                .fullName(fullName)
                .role(Role.USER)
                .build();
        entityManager.persist(user);
        return user;
    }
}
