package com.medicare.backend.features.healthprofile;

import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.family.entity.Family;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import com.medicare.backend.features.healthprofile.repository.HealthProfileRepository;
import jakarta.persistence.EntityManager;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "spring.datasource.url=${test.datasource.url:jdbc:h2:mem:health-profile-pagination-performance;MODE=PostgreSQL;DB_CLOSE_DELAY=-1}",
        "spring.datasource.driver-class-name=${test.datasource.driver:org.h2.Driver}",
        "spring.datasource.username=${test.datasource.username:sa}",
        "spring.datasource.password=${test.datasource.password:}",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.database-platform=${test.jpa.database-platform:org.hibernate.dialect.H2Dialect}",
        "spring.jpa.properties.hibernate.dialect=${test.hibernate.dialect:org.hibernate.dialect.H2Dialect}",
        "spring.jpa.properties.hibernate.generate_statistics=true",
        "spring.flyway.enabled=false",
        "spring.data.redis.repositories.enabled=false",
        "app.jwt.secret=test-secret-that-is-long-enough-for-hmac-signing"
})
class HealthProfilePaginationPerformanceIntegrationTest {

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private HealthProfileRepository repository;

    @Autowired
    private SessionFactory sessionFactory;

    @Test
    @Transactional
    void familyProfilePage_boundsRowsAndUsesContentPlusCountQueries() {
        User owner = User.builder()
                .email("health-profile-pagination-performance@example.com")
                .fullName("Health Profile Performance Owner")
                .role(Role.USER)
                .build();
        entityManager.persist(owner);

        Family family = Family.builder()
                .name("Health profile pagination performance family")
                .owner(owner)
                .build();
        entityManager.persist(family);

        for (int index = 0; index < 205; index++) {
            entityManager.persist(HealthProfile.builder()
                    .family(family)
                    .fullName("Synthetic family profile " + index)
                    .isChild(false)
                    .build());
        }
        entityManager.flush();
        entityManager.clear();

        Statistics statistics = sessionFactory.getStatistics();
        statistics.clear();
        Page<HealthProfile> page = repository.findReadablePageByFamilyIdAndDeletedAtIsNull(
                family.getId(),
                PageRequest.of(0, 200, Sort.by(
                        Sort.Order.asc("createdAt"),
                        Sort.Order.asc("id"))));

        assertThat(page.getContent()).hasSize(200);
        assertThat(page.getTotalElements()).isEqualTo(205);
        assertThat(page.getTotalPages()).isEqualTo(2);
        assertThat(statistics.getQueryExecutionCount()).isEqualTo(2);
    }
}
