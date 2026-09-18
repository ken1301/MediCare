package com.medicare.backend.features.booking;

import com.medicare.backend.core.api.PageResponse;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.AuthProvider;
import com.medicare.backend.features.auth.enums.Gender;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.auth.repository.UserRepository;
import com.medicare.backend.features.booking.dto.response.BookingResponse;
import com.medicare.backend.features.booking.entity.BookingRequest;
import com.medicare.backend.features.booking.enums.BookingRequestType;
import com.medicare.backend.features.booking.enums.BookingStatus;
import com.medicare.backend.features.booking.repository.BookingRequestRepository;
import com.medicare.backend.features.booking.service.BookingService;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import com.medicare.backend.features.healthprofile.repository.HealthProfileRepository;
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
        "spring.datasource.url=${test.datasource.url:jdbc:h2:mem:patient-booking-performance;MODE=PostgreSQL;DB_CLOSE_DELAY=-1}",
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
class PatientBookingPagePerformanceIntegrationTest {

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private SessionFactory sessionFactory;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private HealthProfileRepository healthProfileRepository;

    @Autowired
    private BookingRequestRepository bookingRequestRepository;

    @Autowired
    private BookingService bookingService;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @Transactional
    void patientBookingPageUsesBoundedContentCountAndVerificationQueries() {
        User patient = userRepository.save(user(
                "patient-booking-performance@example.com",
                "Patient booking performance user", Role.USER));
        User doctor = userRepository.save(user(
                "patient-booking-performance-doctor@example.com",
                "Patient booking performance doctor", Role.DOCTOR));
        HealthProfile profile = healthProfileRepository.save(HealthProfile.builder()
                .user(patient)
                .fullName("Synthetic patient profile")
                .gender(Gender.OTHER)
                .isChild(false)
                .build());

        for (int index = 0; index < 205; index++) {
            entityManager.persist(BookingRequest.builder()
                    .patient(patient)
                    .doctor(doctor)
                    .healthProfile(profile)
                    .requestType(BookingRequestType.ONLINE_CHAT)
                    .status(BookingStatus.COMPLETED)
                    .note("Synthetic booking note " + index)
                    .build());
        }
        entityManager.flush();
        entityManager.clear();

        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(patient, "integration-test", java.util.List.of()));
        Statistics statistics = sessionFactory.getStatistics();
        statistics.clear();

        PageResponse<BookingResponse> page = bookingService.getPatientBookingsPage(
                PageRequest.of(0, 200));

        assertThat(page.getContent()).hasSize(200);
        assertThat(page.getTotalElements()).isEqualTo(205);
        assertThat(page.getTotalPages()).isEqualTo(2);
        assertThat(page.getContent())
                .allSatisfy(response -> assertThat(response.getHealthProfileName())
                        .isEqualTo("Synthetic patient profile"));
        assertThat(statistics.getQueryExecutionCount())
                .as("user lookup plus booking content/count and batched doctor verification")
                .isLessThanOrEqualTo(4);
    }

    private static User user(String email, String fullName, Role role) {
        return User.builder()
                .email(email)
                .passwordHash("test-hash")
                .fullName(fullName)
                .gender(Gender.OTHER)
                .role(role)
                .authProvider(AuthProvider.LOCAL)
                .isVerified(true)
                .isActive(true)
                .build();
    }
}
