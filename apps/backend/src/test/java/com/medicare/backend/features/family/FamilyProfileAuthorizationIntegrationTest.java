package com.medicare.backend.features.family;

import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.AuthProvider;
import com.medicare.backend.features.auth.enums.Gender;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.auth.repository.UserRepository;
import com.medicare.backend.features.auth.dto.request.DeleteAccountRequest;
import com.medicare.backend.features.auth.service.AccountDeletionService;
import com.medicare.backend.features.auth.service.RefreshTokenSessionService;
import com.medicare.backend.config.security.JwtService;
import com.medicare.backend.core.exception.ResourceNotFoundException;
import com.medicare.backend.features.family.context.FamilyRequestContext;
import com.medicare.backend.features.family.entity.Family;
import com.medicare.backend.features.family.entity.FamilyMember;
import com.medicare.backend.features.family.enums.FamilyRole;
import com.medicare.backend.features.family.repository.FamilyMemberRepository;
import com.medicare.backend.features.family.repository.FamilyRepository;
import com.medicare.backend.features.healthprofile.dto.response.HealthProfileResponse;
import com.medicare.backend.features.healthprofile.dto.request.HealthProfileUpdateRequest;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import com.medicare.backend.features.healthprofile.entity.ProfilePrivacyGrant;
import com.medicare.backend.features.healthprofile.enums.PrivacyAccessLevel;
import com.medicare.backend.features.healthprofile.repository.HealthProfileRepository;
import com.medicare.backend.features.healthprofile.repository.ProfilePrivacyGrantRepository;
import com.medicare.backend.features.healthprofile.service.HealthProfileService;
import com.medicare.backend.features.family.service.FamilyService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.MediaType;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=${test.datasource.url:jdbc:h2:mem:family-profile-authorization;MODE=PostgreSQL;DB_CLOSE_DELAY=-1}",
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
class FamilyProfileAuthorizationIntegrationTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private FamilyRepository familyRepository;

    @Autowired
    private FamilyMemberRepository familyMemberRepository;

    @Autowired
    private HealthProfileRepository healthProfileRepository;

    @Autowired
    private ProfilePrivacyGrantRepository profilePrivacyGrantRepository;

    @Autowired
    private HealthProfileService healthProfileService;

    @Autowired
    private FamilyService familyService;

    @Autowired
    private AccountDeletionService accountDeletionService;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private RefreshTokenSessionService refreshTokenSessionService;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
        FamilyRequestContext.clear();
    }

    @Test
    @Transactional
    void sharedPersonalProfileIsScopedToGrantedFamilyAndRevocation() {
        User owner = userRepository.saveAndFlush(user("profile-owner@example.com", "Profile owner"));
        User viewer = userRepository.saveAndFlush(user("family-viewer@example.com", "Family viewer"));
        User outsider = userRepository.saveAndFlush(user("family-outsider@example.com", "Family outsider"));

        Family grantedFamily = familyRepository.saveAndFlush(family("Granted family", owner));
        Family otherFamily = familyRepository.saveAndFlush(family("Other family", owner));

        familyMemberRepository.saveAll(List.of(
                member(grantedFamily, owner, FamilyRole.OWNER),
                member(grantedFamily, viewer, FamilyRole.MEMBER),
                member(otherFamily, owner, FamilyRole.OWNER),
                member(otherFamily, viewer, FamilyRole.MEMBER)
        ));
        familyMemberRepository.flush();

        HealthProfile personalProfile = healthProfileRepository.saveAndFlush(
                HealthProfile.builder()
                        .user(owner)
                        .fullName("Owner personal profile")
                        .gender(Gender.OTHER)
                        .isChild(false)
                        .build());
        profilePrivacyGrantRepository.saveAndFlush(ProfilePrivacyGrant.builder()
                .profile(personalProfile)
                .family(grantedFamily)
                .accessLevel(PrivacyAccessLevel.VIEW)
                .build());

        authenticateAs(viewer);
        List<HealthProfileResponse> grantedProfiles =
                healthProfileService.getFamilyHealthProfiles(grantedFamily.getId());
        assertEquals(List.of(personalProfile.getId()),
                grantedProfiles.stream().map(HealthProfileResponse::getId).toList());

        assertEquals(List.of(),
                healthProfileService.getFamilyHealthProfiles(otherFamily.getId()));

        profilePrivacyGrantRepository.revokePersonalProfileGrants(
                grantedFamily.getId(), owner.getId(), java.time.Instant.now());
        assertEquals(List.of(),
                healthProfileService.getFamilyHealthProfiles(grantedFamily.getId()));

        authenticateAs(outsider);
        assertThrows(AccessDeniedException.class,
                () -> healthProfileService.getFamilyHealthProfiles(grantedFamily.getId()));
    }

    @Test
    @Transactional
    void removingMemberRevokesOnlyRemovedFamilyProfileAccess() {
        User owner = userRepository.saveAndFlush(user("removal-owner@example.com", "Removal owner"));
        User target = userRepository.saveAndFlush(user("removal-target@example.com", "Removal target"));

        Family removedFamily = familyRepository.saveAndFlush(family("Removed family", owner));
        Family retainedFamily = familyRepository.saveAndFlush(family("Retained family", owner));
        FamilyMember removedMembership = familyMemberRepository.save(
                member(removedFamily, target, FamilyRole.MEMBER));
        familyMemberRepository.saveAll(List.of(
                member(removedFamily, owner, FamilyRole.OWNER),
                member(retainedFamily, owner, FamilyRole.OWNER),
                member(retainedFamily, target, FamilyRole.MEMBER)
        ));
        familyMemberRepository.flush();

        HealthProfile targetProfile = healthProfileRepository.saveAndFlush(
                HealthProfile.builder()
                        .user(target)
                        .fullName("Removal target profile")
                        .gender(Gender.OTHER)
                        .isChild(false)
                        .build());
        profilePrivacyGrantRepository.saveAllAndFlush(List.of(
                ProfilePrivacyGrant.builder()
                        .profile(targetProfile)
                        .family(removedFamily)
                        .accessLevel(PrivacyAccessLevel.VIEW)
                        .build(),
                ProfilePrivacyGrant.builder()
                        .profile(targetProfile)
                        .family(retainedFamily)
                        .accessLevel(PrivacyAccessLevel.VIEW)
                        .build()
        ));

        authenticateAs(owner);
        familyService.removeMember(removedFamily.getId(), removedMembership.getId());

        assertFalse(familyMemberRepository.existsByFamilyIdAndUserId(
                removedFamily.getId(), target.getId()));
        assertTrue(familyMemberRepository.existsByFamilyIdAndUserId(
                retainedFamily.getId(), target.getId()));
        assertFalse(profilePrivacyGrantRepository
                .findByProfileIdAndFamilyIdAndRevokedAtIsNull(
                        targetProfile.getId(), removedFamily.getId())
                .isPresent());
        assertTrue(profilePrivacyGrantRepository
                .findByProfileIdAndFamilyIdAndRevokedAtIsNull(
                        targetProfile.getId(), retainedFamily.getId())
                .isPresent());

        authenticateAs(target);
        assertThrows(AccessDeniedException.class,
                () -> healthProfileService.getFamilyHealthProfiles(removedFamily.getId()));
        assertEquals(List.of(targetProfile.getId()),
                healthProfileService.getFamilyHealthProfiles(retainedFamily.getId())
                        .stream().map(HealthProfileResponse::getId).toList());
    }

    @Test
    @Transactional
    void dependentEditingRequiresManagementRoleInTheOwningFamily() {
        User owner = userRepository.saveAndFlush(user("dependent-owner@example.com", "Dependent owner"));
        User member = userRepository.saveAndFlush(user("dependent-member@example.com", "Dependent member"));
        User otherFamilyMember = userRepository.saveAndFlush(
                user("dependent-other-family@example.com", "Other family member"));

        Family owningFamily = familyRepository.saveAndFlush(family("Owning family", owner));
        Family otherFamily = familyRepository.saveAndFlush(family("Other family", owner));
        familyMemberRepository.saveAllAndFlush(List.of(
                member(owningFamily, owner, FamilyRole.OWNER),
                member(owningFamily, member, FamilyRole.MEMBER),
                member(otherFamily, owner, FamilyRole.OWNER),
                member(otherFamily, otherFamilyMember, FamilyRole.MEMBER)
        ));

        HealthProfile dependent = healthProfileRepository.saveAndFlush(
                HealthProfile.builder()
                        .user(null)
                        .family(owningFamily)
                        .fullName("Dependent before edit")
                        .dateOfBirth(java.time.LocalDate.of(2020, 1, 1))
                        .gender(Gender.OTHER)
                        .relationship("Child")
                        .isChild(true)
                        .build());
        HealthProfileUpdateRequest update = HealthProfileUpdateRequest.builder()
                .fullName("Dependent after edit")
                .dateOfBirth(dependent.getDateOfBirth())
                .gender(Gender.OTHER)
                .relationship("Child")
                .build();

        authenticateAs(owner);
        healthProfileService.updateHealthProfile(dependent.getId(), update);
        assertEquals("Dependent after edit", healthProfileRepository
                .findById(dependent.getId()).orElseThrow().getFullName());

        authenticateAs(member);
        assertThrows(AccessDeniedException.class,
                () -> healthProfileService.updateHealthProfile(dependent.getId(), update));

        authenticateAs(otherFamilyMember);
        assertThrows(AccessDeniedException.class,
                () -> healthProfileService.updateHealthProfile(dependent.getId(), update));
    }

    @Test
    @Transactional
    void accountDeletionRevokesPersonalGrantsAndPreservesFamilyDependentAccess() {
        User owner = userRepository.saveAndFlush(user("deletion-owner@example.com", "Deletion owner"));
        User target = userRepository.saveAndFlush(user("deletion-target@example.com", "Deletion target"));
        target.setAuthProvider(AuthProvider.GOOGLE);
        userRepository.saveAndFlush(target);

        Family firstFamily = familyRepository.saveAndFlush(family("Deletion family one", owner));
        Family secondFamily = familyRepository.saveAndFlush(family("Deletion family two", owner));
        familyMemberRepository.saveAllAndFlush(List.of(
                member(firstFamily, owner, FamilyRole.OWNER),
                member(firstFamily, target, FamilyRole.MEMBER),
                member(secondFamily, owner, FamilyRole.OWNER),
                member(secondFamily, target, FamilyRole.MEMBER)
        ));

        HealthProfile personalProfile = healthProfileRepository.saveAndFlush(
                HealthProfile.builder()
                        .user(target)
                        .fullName("Target personal profile")
                        .gender(Gender.OTHER)
                        .isChild(false)
                        .build());
        profilePrivacyGrantRepository.saveAllAndFlush(List.of(
                ProfilePrivacyGrant.builder()
                        .profile(personalProfile)
                        .family(firstFamily)
                        .accessLevel(PrivacyAccessLevel.VIEW)
                        .build(),
                ProfilePrivacyGrant.builder()
                        .profile(personalProfile)
                        .family(secondFamily)
                        .accessLevel(PrivacyAccessLevel.VIEW)
                        .build()
        ));

        HealthProfile familyDependent = healthProfileRepository.saveAndFlush(
                HealthProfile.builder()
                        .user(null)
                        .family(firstFamily)
                        .fullName("Shared family dependent")
                        .gender(Gender.OTHER)
                        .isChild(true)
                        .build());

        authenticateAs(target);
        DeleteAccountRequest request = new DeleteAccountRequest();
        request.setConfirmation("DELETE");
        accountDeletionService.deleteCurrentUser(request);

        User deletedUser = userRepository.findById(target.getId()).orElseThrow();
        assertFalse(deletedUser.getIsActive());
        assertEquals("Deleted user", deletedUser.getFullName());
        assertFalse(familyMemberRepository.existsByFamilyIdAndUserId(
                firstFamily.getId(), target.getId()));
        assertFalse(familyMemberRepository.existsByFamilyIdAndUserId(
                secondFamily.getId(), target.getId()));
        assertTrue(profilePrivacyGrantRepository
                .findByProfileIdAndRevokedAtIsNull(personalProfile.getId())
                .isEmpty());
        HealthProfile deletedPersonalProfile = healthProfileRepository.findById(personalProfile.getId()).orElseThrow();
        assertNull(deletedPersonalProfile.getUser());
        assertNotNull(deletedPersonalProfile.getDeletedAt());

        authenticateAs(owner);
        assertEquals(List.of(familyDependent.getId()),
                healthProfileService.getFamilyHealthProfiles(firstFamily.getId())
                        .stream().map(HealthProfileResponse::getId).toList());
    }

    @Test
    void concurrentMemberRemovalSerializesFamilyLockAndRevocation() throws Exception {
        User owner = userRepository.saveAndFlush(user("concurrent-owner@example.com", "Concurrent owner"));
        User target = userRepository.saveAndFlush(user("concurrent-target@example.com", "Concurrent target"));
        Family family = familyRepository.saveAndFlush(family("Concurrent family", owner));
        FamilyMember targetMembership = familyMemberRepository.saveAndFlush(
                member(family, target, FamilyRole.MEMBER));
        familyMemberRepository.saveAndFlush(member(family, owner, FamilyRole.OWNER));

        HealthProfile targetProfile = healthProfileRepository.saveAndFlush(
                HealthProfile.builder()
                        .user(target)
                        .fullName("Concurrent target profile")
                        .gender(Gender.OTHER)
                        .isChild(false)
                        .build());
        profilePrivacyGrantRepository.saveAndFlush(ProfilePrivacyGrant.builder()
                .profile(targetProfile)
                .family(family)
                .accessLevel(PrivacyAccessLevel.VIEW)
                .build());

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<String> first = executor.submit(() -> removeMemberInTransaction(
                    owner, family.getId(), targetMembership.getId(), ready, start));
            Future<String> second = executor.submit(() -> removeMemberInTransaction(
                    owner, family.getId(), targetMembership.getId(), ready, start));

            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();

            List<String> outcomes = List.of(first.get(20, TimeUnit.SECONDS),
                    second.get(20, TimeUnit.SECONDS));
            assertEquals(1, outcomes.stream().filter("REMOVED"::equals).count());
            assertEquals(1, outcomes.stream().filter("MISSING"::equals).count());
        } finally {
            start.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS));
            SecurityContextHolder.clearContext();
            FamilyRequestContext.clear();
        }

        assertFalse(familyMemberRepository.existsByFamilyIdAndUserId(
                family.getId(), target.getId()));
        assertTrue(profilePrivacyGrantRepository
                .findByProfileIdAndFamilyIdAndRevokedAtIsNull(
                        targetProfile.getId(), family.getId())
                .isEmpty());
    }

    @Test
    void familyProfileReadIsEnforcedAtHttpBoundary() throws Exception {
        User owner = userRepository.saveAndFlush(user("http-owner@example.com", "HTTP owner"));
        User viewer = userRepository.saveAndFlush(user("http-viewer@example.com", "HTTP viewer"));
        User outsider = userRepository.saveAndFlush(user("http-outsider@example.com", "HTTP outsider"));

        Family family = familyRepository.saveAndFlush(family("HTTP family", owner));
        familyMemberRepository.saveAllAndFlush(List.of(
                member(family, owner, FamilyRole.OWNER),
                member(family, viewer, FamilyRole.MEMBER)
        ));

        HealthProfile personalProfile = healthProfileRepository.saveAndFlush(
                HealthProfile.builder()
                        .user(owner)
                        .fullName("HTTP owner profile")
                        .gender(Gender.OTHER)
                        .isChild(false)
                        .build());
        profilePrivacyGrantRepository.saveAndFlush(ProfilePrivacyGrant.builder()
                .profile(personalProfile)
                .family(family)
                .accessLevel(PrivacyAccessLevel.VIEW)
                .build());

        mockMvc.perform(get("/families/{familyId}/health-profiles", family.getId())
                        .header("Authorization", "Bearer " + jwtService.generateToken(viewer))
                        .header("X-Family-Id", family.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].id").value(personalProfile.getId()));

        mockMvc.perform(get("/families/{familyId}/health-profiles", family.getId())
                        .header("Authorization", "Bearer " + jwtService.generateToken(outsider))
                        .header("X-Family-Id", family.getId()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void profileDetailReadScopesPersonalGrantToSelectedFamilyAtHttpBoundary() throws Exception {
        User owner = userRepository.saveAndFlush(user("detail-owner@example.com", "Detail owner"));
        User viewer = userRepository.saveAndFlush(user("detail-viewer@example.com", "Detail viewer"));

        Family grantedFamily = familyRepository.saveAndFlush(family("Detail granted family", owner));
        Family otherFamily = familyRepository.saveAndFlush(family("Detail other family", owner));
        familyMemberRepository.saveAllAndFlush(List.of(
                member(grantedFamily, owner, FamilyRole.OWNER),
                member(grantedFamily, viewer, FamilyRole.MEMBER),
                member(otherFamily, owner, FamilyRole.OWNER),
                member(otherFamily, viewer, FamilyRole.MEMBER)
        ));

        HealthProfile personalProfile = healthProfileRepository.saveAndFlush(
                HealthProfile.builder()
                        .user(owner)
                        .fullName("Detail owner profile")
                        .gender(Gender.OTHER)
                        .isChild(false)
                        .build());
        profilePrivacyGrantRepository.saveAndFlush(ProfilePrivacyGrant.builder()
                .profile(personalProfile)
                .family(grantedFamily)
                .accessLevel(PrivacyAccessLevel.VIEW)
                .build());

        String viewerToken = "Bearer " + jwtService.generateToken(viewer);

        mockMvc.perform(get("/health-profiles/{id}", personalProfile.getId())
                        .header("Authorization", viewerToken)
                        .header("X-Family-Id", grantedFamily.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.id").value(personalProfile.getId()))
                .andExpect(jsonPath("$.data.fullName").value("Detail owner profile"));

        mockMvc.perform(get("/health-profiles/{id}", personalProfile.getId())
                        .header("Authorization", viewerToken)
                        .header("X-Family-Id", otherFamily.getId()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void dependentWriteAuthorizationIsEnforcedAtHttpBoundary() throws Exception {
        User owner = userRepository.saveAndFlush(user("write-owner@example.com", "Write owner"));
        User adminUser = userRepository.saveAndFlush(user("write-admin@example.com", "Write admin"));
        User memberUser = userRepository.saveAndFlush(user("write-member@example.com", "Write member"));
        User otherFamilyMember = userRepository.saveAndFlush(
                user("write-other-family@example.com", "Other family member"));

        Family owningFamily = familyRepository.saveAndFlush(family("Write owning family", owner));
        Family otherFamily = familyRepository.saveAndFlush(family("Write other family", owner));
        familyMemberRepository.saveAllAndFlush(List.of(
                member(owningFamily, owner, FamilyRole.OWNER),
                member(owningFamily, adminUser, FamilyRole.ADMIN),
                member(owningFamily, memberUser, FamilyRole.MEMBER),
                member(otherFamily, owner, FamilyRole.OWNER),
                member(otherFamily, otherFamilyMember, FamilyRole.MEMBER)
        ));

        HealthProfile dependent = healthProfileRepository.saveAndFlush(
                HealthProfile.builder()
                        .user(null)
                        .family(owningFamily)
                        .fullName("Dependent before HTTP edit")
                        .dateOfBirth(java.time.LocalDate.of(2020, 1, 1))
                        .gender(Gender.OTHER)
                        .relationship("Child")
                        .isChild(true)
                        .build());
        String updateJson = """
                {
                  "fullName": "Dependent after HTTP edit",
                  "dateOfBirth": "2020-01-01",
                  "gender": "OTHER",
                  "relationship": "Child"
                }
                """;

        mockMvc.perform(put("/health-profiles/{id}", dependent.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateJson)
                        .header("Authorization", "Bearer " + jwtService.generateToken(owner))
                        .header("X-Family-Id", owningFamily.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.fullName").value("Dependent after HTTP edit"));

        mockMvc.perform(put("/health-profiles/{id}", dependent.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateJson)
                        .header("Authorization", "Bearer " + jwtService.generateToken(adminUser))
                        .header("X-Family-Id", owningFamily.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.fullName").value("Dependent after HTTP edit"));

        mockMvc.perform(put("/health-profiles/{id}", dependent.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateJson)
                        .header("Authorization", "Bearer " + jwtService.generateToken(memberUser))
                        .header("X-Family-Id", owningFamily.getId()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false));

        mockMvc.perform(put("/health-profiles/{id}", dependent.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateJson)
                        .header("Authorization", "Bearer " + jwtService.generateToken(otherFamilyMember))
                        .header("X-Family-Id", otherFamily.getId()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void pagedFamilyProfileReadPreservesDeduplicationAndPrivacyBoundary() throws Exception {
        User owner = userRepository.saveAndFlush(user("paged-owner@example.com", "Paged owner"));
        User viewer = userRepository.saveAndFlush(user("paged-viewer@example.com", "Paged viewer"));
        User outsider = userRepository.saveAndFlush(user("paged-outsider@example.com", "Paged outsider"));

        Family family = familyRepository.saveAndFlush(family("Paged family", owner));
        familyMemberRepository.saveAllAndFlush(List.of(
                member(family, owner, FamilyRole.OWNER),
                member(family, viewer, FamilyRole.MEMBER)
        ));

        HealthProfile personalProfile = healthProfileRepository.saveAndFlush(
                HealthProfile.builder()
                        .user(owner)
                        .fullName("Paged personal")
                        .gender(Gender.OTHER)
                        .isChild(false)
                        .build());
        profilePrivacyGrantRepository.saveAndFlush(ProfilePrivacyGrant.builder()
                .profile(personalProfile)
                .family(family)
                .accessLevel(PrivacyAccessLevel.VIEW)
                .build());

        HealthProfile familyProfile = healthProfileRepository.saveAndFlush(
                HealthProfile.builder()
                        .user(owner)
                        .family(family)
                        .fullName("Paged family-owned")
                        .gender(Gender.OTHER)
                        .isChild(false)
                        .build());

        mockMvc.perform(get("/families/{familyId}/health-profiles/v2", family.getId())
                        .param("page", "0")
                        .param("size", "1")
                        .header("Authorization", "Bearer " + jwtService.generateToken(viewer))
                        .header("X-Family-Id", family.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].id").value(familyProfile.getId()))
                .andExpect(jsonPath("$.data.content[0].fullName").value("Paged family-owned"));

        mockMvc.perform(get("/families/{familyId}/health-profiles/v2", family.getId())
                        .header("Authorization", "Bearer " + jwtService.generateToken(outsider))
                        .header("X-Family-Id", family.getId()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false));
    }

    private String removeMemberInTransaction(
            User owner,
            Long familyId,
            Long memberId,
            CountDownLatch ready,
            CountDownLatch start
    ) throws InterruptedException {
        authenticateAs(owner);
        ready.countDown();
        assertTrue(start.await(10, TimeUnit.SECONDS));
        try {
            new TransactionTemplate(transactionManager)
                    .executeWithoutResult(status -> familyService.removeMember(familyId, memberId));
            return "REMOVED";
        } catch (ResourceNotFoundException exception) {
            return "MISSING";
        } finally {
            SecurityContextHolder.clearContext();
            FamilyRequestContext.clear();
        }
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

    private static Family family(String name, User owner) {
        return Family.builder()
                .name(name)
                .owner(owner)
                .build();
    }

    private static FamilyMember member(Family family, User user, FamilyRole role) {
        return FamilyMember.builder()
                .family(family)
                .user(user)
                .role(role)
                .build();
    }

    private static void authenticateAs(User user) {
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(
                        user.getEmail(), "integration-test", List.of()));
    }
}
