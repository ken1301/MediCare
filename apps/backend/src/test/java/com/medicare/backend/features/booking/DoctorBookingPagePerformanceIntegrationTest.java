package com.medicare.backend.features.booking;

import com.medicare.backend.core.api.PageResponse;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.AuthProvider;
import com.medicare.backend.features.auth.enums.Gender;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.booking.dto.response.BookingResponse;
import com.medicare.backend.features.booking.entity.BookingRequest;
import com.medicare.backend.features.booking.enums.BookingRequestType;
import com.medicare.backend.features.booking.enums.BookingStatus;
import com.medicare.backend.features.booking.service.BookingService;
import com.medicare.backend.features.doctorverification.entity.DoctorVerification;
import com.medicare.backend.features.doctorverification.enums.VerificationStatus;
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
        "spring.datasource.url=${test.datasource.url:jdbc:h2:mem:doctor-booking-performance;MODE=PostgreSQL;DB_CLOSE_DELAY=-1}",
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
class DoctorBookingPagePerformanceIntegrationTest {

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private SessionFactory sessionFactory;

    @Autowired
    private BookingService bookingService;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @Transactional
    void doctorBookingPageUsesBoundedContentCountAndVerificationQueries() {
        User doctor = user(
                "doctor-booking-performance@example.com",
                "Doctor booking performance user",
                Role.DOCTOR);
        User patient = user(
                "doctor-booking-performance-patient@example.com",
                "Doctor booking performance patient",
                Role.USER);
        entityManager.persist(doctor);
        entityManager.persist(patient);
        entityManager.persist(DoctorVerification.builder()
                .user(doctor)
                .certificationNumber("CERT-DOCTOR-BOOKING")
                .specialty("General practice")
                .hospitalName("Synthetic hospital")
                .status(VerificationStatus.APPROVED)
                .build());
        HealthProfile profile = HealthProfile.builder()
                .user(patient)
                .fullName("Synthetic patient profile")
                .gender(Gender.OTHER)
                .isChild(false)
                .build();
        entityManager.persist(profile);

        for (int index = 0; index < 205; index++) {
            entityManager.persist(BookingRequest.builder()
                    .patient(patient)
                    .doctor(doctor)
                    .healthProfile(profile)
                    .requestType(BookingRequestType.ONLINE_CHAT)
                    .status(BookingStatus.COMPLETED)
                    .note("Synthetic doctor booking note " + index)
                    .build());
        }
        entityManager.flush();
        entityManager.clear();

        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(doctor, "integration-test", java.util.List.of()));
        Statistics statistics = sessionFactory.getStatistics();
        statistics.clear();

        PageResponse<BookingResponse> page = bookingService.getDoctorBookingsPage(
                PageRequest.of(0, 200));

        assertThat(page.getContent()).hasSize(200);
        assertThat(page.getTotalElements()).isEqualTo(205);
        assertThat(page.getTotalPages()).isEqualTo(2);
        assertThat(page.getContent())
                .allSatisfy(response -> {
                    assertThat(response.getDoctorSpecialty()).isEqualTo("General practice");
                    assertThat(response.getHealthProfileName()).isEqualTo("Synthetic patient profile");
                });
        assertThat(statistics.getQueryExecutionCount())
                .as("user lookup, approval check, booking content/count, and batched doctor verification")
                .isLessThanOrEqualTo(5);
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
