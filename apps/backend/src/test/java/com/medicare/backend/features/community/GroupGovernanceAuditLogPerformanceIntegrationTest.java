package com.medicare.backend.features.community;

import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.community.entity.ChatGroup;
import com.medicare.backend.features.community.entity.GroupGovernanceAuditLog;
import com.medicare.backend.features.community.enums.GroupGovernanceAuditAction;
import com.medicare.backend.features.community.repository.GroupGovernanceAuditLogRepository;
import jakarta.persistence.EntityManager;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.transaction.TestTransaction;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "spring.datasource.url=${test.datasource.url:jdbc:h2:mem:governance-audit-performance;MODE=PostgreSQL;DB_CLOSE_DELAY=-1}",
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
class GroupGovernanceAuditLogPerformanceIntegrationTest {

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private GroupGovernanceAuditLogRepository repository;

    @Autowired
    private SessionFactory sessionFactory;

    @Test
    @Transactional
    void recentGovernanceQueryBoundsRowsAndUsesOneSelect() {
        User actor = User.builder()
                .email("governance-performance@example.com")
                .fullName("Governance Performance")
                .role(Role.ADMIN)
                .build();
        ChatGroup group = ChatGroup.builder()
                .name("Governance performance group")
                .isPrivate(false)
                .build();
        entityManager.persist(actor);
        entityManager.persist(group);

        Instant start = Instant.parse("2026-01-01T00:00:00Z");
        for (int index = 0; index < 205; index++) {
            GroupGovernanceAuditLog log = GroupGovernanceAuditLog.builder()
                    .group(group)
                    .actor(actor)
                    .action(GroupGovernanceAuditAction.GROUP_FROZEN)
                    .note("synthetic-" + index)
                    .build();
            log.setCreatedAt(start.plusSeconds(index));
            log.setUpdatedAt(start.plusSeconds(index));
            entityManager.persist(log);
        }
        entityManager.flush();
        entityManager.clear();

        Statistics statistics = sessionFactory.getStatistics();
        statistics.clear();
        var rows = repository.findRecentByGroupIdWithUsers(group.getId(), PageRequest.of(0, 200));

        assertThat(rows).hasSize(200);
        assertThat(rows.get(0).getNote()).isEqualTo("synthetic-204");
        assertThat(statistics.getQueryExecutionCount()).isEqualTo(1);

        statistics.clear();
        var page = repository.findPageByGroupIdWithUsers(group.getId(), PageRequest.of(0, 50));

        assertThat(page.getContent()).hasSize(50);
        assertThat(page.getTotalElements()).isEqualTo(205);
        assertThat(page.getContent().get(0).getNote()).isEqualTo("synthetic-204");
        assertThat(statistics.getQueryExecutionCount()).isEqualTo(2);
    }
}
