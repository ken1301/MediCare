package com.medicare.backend.features.careagent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.AuthProvider;
import com.medicare.backend.features.auth.enums.Gender;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.auth.repository.UserRepository;
import com.medicare.backend.features.careagent.check.PrescriptionCheckResult;
import com.medicare.backend.features.careagent.check.PrescriptionCheckService;
import com.medicare.backend.features.healthprofile.dto.DeclaredAllergy;
import com.medicare.backend.features.healthprofile.dto.request.UpdateDrugAllergiesRequest;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import com.medicare.backend.features.healthprofile.enums.DrugAllergyKind;
import com.medicare.backend.features.healthprofile.enums.DrugAllergyStatus;
import com.medicare.backend.features.healthprofile.repository.HealthProfileRepository;
import com.medicare.backend.features.healthprofile.service.DrugAllergyService;
import com.medicare.backend.features.medication.entity.Medication;
import com.medicare.backend.features.medication.enums.MedicationFrequency;
import com.medicare.backend.features.medication.enums.MedicationStatus;
import com.medicare.backend.features.medication.repository.MedicationRepository;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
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
    @Autowired
    private MedicationRepository medications;
    @Autowired
    private PrescriptionCheckService checks;

    private HealthProfile profile;

    @BeforeEach
    void signIn() {
        User owner = newUser();
        profile = profiles.saveAndFlush(HealthProfile.builder()
                .user(owner).fullName("Care agent profile").gender(Gender.OTHER).isChild(false).build());
        signInAs(owner);
    }

    private User newUser() {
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

    private static void signInAs(User user) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user.getEmail(), null, List.of()));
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

    @Test
    void comparesOnlyWithMedicinesStillInUse() {
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
        medicine("Panadol hết hôm qua", MedicationStatus.ACTIVE, today.minusDays(1));
        medicine("Panadol đã hủy", MedicationStatus.CANCELLED, null);
        medicine("Panadol đã xong", MedicationStatus.COMPLETED, today.plusDays(3));
        assertEquals(List.of(), findings("Hapacol"));

        medicine("Panadol hết hôm nay", MedicationStatus.ACTIVE, today);
        medicine("Tylenol lâu dài", MedicationStatus.ACTIVE, null);
        assertEquals(List.of("Panadol hết hôm nay", "Tylenol lâu dài"), findings("Hapacol"));
    }

    @Test
    void repeatsTheFreeTextAllergyNoteUnchanged() {
        assertNull(checks.check(profile.getId(), List.of("Hapacol")).allergyNote());
        profile.setAllergies("  ");
        profile = profiles.saveAndFlush(profile);
        assertNull(checks.check(profile.getId(), List.of("Hapacol")).allergyNote());
        profile.setAllergies("Dị ứng hải sản, kháng sinh");
        profile = profiles.saveAndFlush(profile);

        PrescriptionCheckResult result = checks.check(profile.getId(), List.of("Hapacol"));

        assertEquals("Dị ứng hải sản, kháng sinh", result.allergyNote());
        assertEquals(DrugAllergyStatus.NOT_DECLARED, result.allergyStatus());
    }

    @Test
    void someoneElseCannotCheckAgainstThisProfile() {
        signInAs(newUser());

        assertThrows(AccessDeniedException.class, () -> checks.check(profile.getId(), List.of("Hapacol")));
    }

    private List<String> findings(String name) {
        return checks.check(profile.getId(), List.of(name)).items().get(0).findings().stream()
                .flatMap(finding -> finding.otherMedicines().stream())
                .toList();
    }

    private void medicine(String name, MedicationStatus status, LocalDate endDate) {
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
