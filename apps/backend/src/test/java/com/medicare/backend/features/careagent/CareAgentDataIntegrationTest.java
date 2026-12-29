package com.medicare.backend.features.careagent;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.AuthProvider;
import com.medicare.backend.features.auth.enums.Gender;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.auth.repository.UserRepository;
import com.medicare.backend.features.healthprofile.dto.DeclaredAllergy;
import com.medicare.backend.features.healthprofile.dto.request.UpdateDrugAllergiesRequest;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import com.medicare.backend.features.healthprofile.enums.DrugAllergyKind;
import com.medicare.backend.features.healthprofile.enums.DrugAllergyStatus;
import com.medicare.backend.features.healthprofile.repository.HealthProfileRepository;
import com.medicare.backend.features.healthprofile.service.DrugAllergyService;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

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
class CareAgentDataIntegrationTest {

    @Autowired
    private UserRepository users;
    @Autowired
    private HealthProfileRepository profiles;
    @Autowired
    private DrugAllergyService drugAllergies;

    private HealthProfile profile;

    @BeforeEach
    void signIn() {
        User owner = users.saveAndFlush(User.builder()
                .email("care-agent-" + UUID.randomUUID() + "@example.com")
                .passwordHash("test-hash")
                .fullName("Care agent owner")
                .gender(Gender.OTHER)
                .role(Role.USER)
                .authProvider(AuthProvider.LOCAL)
                .isVerified(true)
                .isActive(true)
                .build());
        profile = profiles.saveAndFlush(HealthProfile.builder()
                .user(owner).fullName("Care agent profile").gender(Gender.OTHER).isChild(false).build());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(owner.getEmail(), null, List.of()));
    }

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void savingTheSameAllergyAgainKeepsOneRow() {
        assertEquals(DrugAllergyStatus.NOT_DECLARED, drugAllergies.get(profile.getId()).status());
        var penicillin = new DeclaredAllergy(DrugAllergyKind.GROUP, "penicillin");
        var ibuprofen = new DeclaredAllergy(DrugAllergyKind.INGREDIENT, "ibuprofen");

        drugAllergies.update(profile.getId(),
                new UpdateDrugAllergiesRequest(DrugAllergyStatus.DECLARED, List.of(penicillin)));
        drugAllergies.update(profile.getId(),
                new UpdateDrugAllergiesRequest(DrugAllergyStatus.DECLARED, List.of(penicillin, ibuprofen)));

        assertEquals(DrugAllergyStatus.DECLARED, drugAllergies.get(profile.getId()).status());
        assertEquals(List.of(penicillin, ibuprofen), drugAllergies.declared(profile.getId()));

        drugAllergies.update(profile.getId(), new UpdateDrugAllergiesRequest(DrugAllergyStatus.NONE, List.of()));
        assertEquals(List.of(), drugAllergies.declared(profile.getId()));
    }
}
