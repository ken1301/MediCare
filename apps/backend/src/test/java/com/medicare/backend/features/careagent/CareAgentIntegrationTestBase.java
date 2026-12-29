package com.medicare.backend.features.careagent;

import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.AuthProvider;
import com.medicare.backend.features.auth.enums.Gender;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.auth.repository.UserRepository;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import com.medicare.backend.features.healthprofile.repository.HealthProfileRepository;
import com.medicare.backend.features.medication.entity.Medication;
import com.medicare.backend.features.medication.enums.MedicationFrequency;
import com.medicare.backend.features.medication.enums.MedicationStatus;
import com.medicare.backend.features.medication.repository.MedicationRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

/** One signed-in owner with an own profile; subclasses share the same Spring context. */
@SpringBootTest(properties = {
        "spring.datasource.url=${test.datasource.url:jdbc:h2:mem:care-agent-data;MODE=PostgreSQL;DB_CLOSE_DELAY=-1}",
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
public abstract class CareAgentIntegrationTestBase {

    @Autowired
    protected UserRepository users;
    @Autowired
    protected HealthProfileRepository profiles;
    @Autowired
    protected MedicationRepository medications;

    protected User owner;
    protected HealthProfile profile;

    @BeforeEach
    void signIn() {
        owner = newUser();
        profile = profiles.saveAndFlush(HealthProfile.builder()
                .user(owner).fullName("Care agent profile").gender(Gender.OTHER).isChild(false).build());
        signInAs(owner);
    }

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    protected User newUser() {
        return users.saveAndFlush(User.builder()
                .email("care-agent-" + UUID.randomUUID() + "@example.com")
                .passwordHash("test-hash")
                .fullName("Care agent owner")
                .gender(Gender.OTHER)
                .role(Role.USER)
                .authProvider(AuthProvider.LOCAL)
                .isVerified(true)
                .isActive(true)
                .build());
    }

    protected static void signInAs(User user) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user.getEmail(), null, List.of()));
    }

    protected void medicine(String name, MedicationStatus status, LocalDate endDate) {
        medications.saveAndFlush(Medication.builder()
                .healthProfile(profile)
                .medicineName(name)
                .frequency(MedicationFrequency.DAILY)
                .startDate(LocalDate.of(2026, 1, 1))
                .endDate(endDate)
                .status(status)
                .build());
    }
}
