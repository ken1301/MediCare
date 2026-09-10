package com.medicare.backend.features.community;

import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.community.entity.GroupCreationRequest;
import com.medicare.backend.features.community.enums.GroupCreationRequestStatus;
import com.medicare.backend.features.community.repository.GroupCreationRequestRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "spring.datasource.url=${test.datasource.url:jdbc:h2:mem:group-request-pagination;MODE=PostgreSQL;DB_CLOSE_DELAY=-1}",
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
class GroupCreationRequestPaginationIntegrationTest {

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private GroupCreationRequestRepository repository;

    @Test
    @Transactional
    void groupRequestListsPageAtDatabaseBoundaryAndKeepRequesterScope() {
        User firstDoctor = persistUser("group-request-doctor-1@example.com", "Doctor One");
        User secondDoctor = persistUser("group-request-doctor-2@example.com", "Doctor Two");
        persistRequest(firstDoctor, "Request One");
        persistRequest(firstDoctor, "Request Two");
        persistRequest(secondDoctor, "Request Three");
        entityManager.flush();
        entityManager.clear();

        Page<GroupCreationRequest> allPage = repository.findPageOrderByCreatedAtDesc(PageRequest.of(0, 2));
        Page<GroupCreationRequest> minePage = repository.findPageByRequesterIdOrderByCreatedAtDesc(
                firstDoctor.getId(),
                PageRequest.of(0, 30)
        );

        assertThat(allPage.getContent()).hasSize(2);
        assertThat(allPage.getTotalElements()).isEqualTo(3);
        assertThat(allPage.getTotalPages()).isEqualTo(2);
        assertThat(minePage.getContent()).hasSize(2);
        assertThat(minePage.getTotalElements()).isEqualTo(2);
        assertThat(minePage.getContent())
                .allMatch(request -> request.getRequester().getId().equals(firstDoctor.getId()));
    }

    private User persistUser(String email, String fullName) {
        User user = User.builder()
                .email(email)
                .fullName(fullName)
                .role(Role.DOCTOR)
                .build();
        entityManager.persist(user);
        return user;
    }

    private void persistRequest(User requester, String name) {
        entityManager.persist(GroupCreationRequest.builder()
                .requester(requester)
                .groupType("SPECIALTY_PUBLIC")
                .name(name)
                .shortDescription("Short")
                .detailedPurpose("Purpose")
                .category("Nhi khoa")
                .status(GroupCreationRequestStatus.PENDING)
                .build());
    }
}
