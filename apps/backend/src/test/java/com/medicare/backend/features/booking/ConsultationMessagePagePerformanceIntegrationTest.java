package com.medicare.backend.features.booking;

import com.medicare.backend.core.api.PageResponse;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.AuthProvider;
import com.medicare.backend.features.auth.enums.Gender;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.auth.repository.UserRepository;
import com.medicare.backend.features.booking.dto.response.ConsultationMessageResponse;
import com.medicare.backend.features.booking.entity.ConsultationMessage;
import com.medicare.backend.features.booking.entity.ConsultationThread;
import com.medicare.backend.features.booking.repository.ConsultationMessageRepository;
import com.medicare.backend.features.booking.repository.ConsultationThreadRepository;
import com.medicare.backend.features.booking.service.ConsultationMessageService;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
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
        "spring.datasource.url=${test.datasource.url:jdbc:h2:mem:consultation-message-performance;MODE=PostgreSQL;DB_CLOSE_DELAY=-1}",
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
class ConsultationMessagePagePerformanceIntegrationTest {

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private SessionFactory sessionFactory;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ConsultationThreadRepository consultationThreadRepository;

    @Autowired
    private ConsultationMessageRepository consultationMessageRepository;

    @Autowired
    private ConsultationMessageService consultationMessageService;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @Transactional
    void consultationMessagePageUsesBoundedContentAndCountQueries() {
        User patient = userRepository.save(user(
                "consultation-message-performance@example.com",
                "Consultation message performance patient"));
        User doctor = userRepository.save(user(
                "consultation-message-performance-doctor@example.com",
                "Consultation message performance doctor"));
        HealthProfile profile = HealthProfile.builder()
                .user(patient)
                .fullName(patient.getFullName())
                .build();
        entityManager.persist(profile);
        ConsultationThread thread = consultationThreadRepository.save(ConsultationThread.builder()
                .patient(patient)
                .doctor(doctor)
                .healthProfile(profile)
                .build());

        for (int index = 0; index < 205; index++) {
            entityManager.persist(ConsultationMessage.builder()
                    .thread(thread)
                    .sender(index % 2 == 0 ? patient : doctor)
                    .content("Synthetic consultation message " + index)
                    .build());
        }
        entityManager.flush();
        entityManager.clear();

        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(patient, "integration-test", java.util.List.of()));
        Statistics statistics = sessionFactory.getStatistics();
        statistics.clear();

        PageResponse<ConsultationMessageResponse> page = consultationMessageService.getMessagesPage(
                thread.getId(), PageRequest.of(0, 200));

        assertThat(page.getContent()).hasSize(200);
        assertThat(page.getTotalElements()).isEqualTo(205);
        assertThat(page.getTotalPages()).isEqualTo(2);
        assertThat(page.getContent().get(0).getContent()).isEqualTo("Synthetic consultation message 204");
        assertThat(statistics.getQueryExecutionCount())
                .as("user/thread authorization plus message content/count with sender fetch")
                .isLessThanOrEqualTo(4);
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
