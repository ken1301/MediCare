package com.medicare.backend.features.security;

import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.repository.UserRepository;
import com.medicare.backend.features.family.context.FamilyRequestContext;
import com.medicare.backend.features.family.entity.Family;
import com.medicare.backend.features.family.entity.FamilyMember;
import com.medicare.backend.features.family.enums.FamilyRole;
import com.medicare.backend.features.family.repository.FamilyMemberRepository;
import com.medicare.backend.features.family.util.FamilySecurityUtil;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import com.medicare.backend.features.healthprofile.repository.HealthProfileRepository;
import com.medicare.backend.features.healthprofile.repository.ProfilePrivacyGrantRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserDataIsolationContractTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private FamilyMemberRepository familyMemberRepository;
    @Mock
    private HealthProfileRepository healthProfileRepository;
    @Mock
    private ProfilePrivacyGrantRepository profilePrivacyGrantRepository;

    private FamilySecurityUtil familySecurityUtil;
    private User currentUser;

    @BeforeEach
    void setUp() {
        familySecurityUtil = new FamilySecurityUtil(
                userRepository, familyMemberRepository, healthProfileRepository, profilePrivacyGrantRepository);
        currentUser = User.builder()
                .email("parent@example.com")
                .fullName("Parent")
                .passwordHash("hash")
                .build();
        currentUser.setId(1L);

        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(
                        "parent@example.com", "n/a", List.of()));
        when(userRepository.findByEmail("parent@example.com")).thenReturn(Optional.of(currentUser));
    }

    @AfterEach
    void tearDown() {
        FamilyRequestContext.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    void activeFamilyContext_deniesProfileFromAnotherFamily() {
        Family activeFamily = family(10L);
        Family otherFamily = family(20L);
        HealthProfile profile = profile(99L, otherFamily, currentUser);
        FamilyRequestContext.set(activeFamily.getId(), FamilyRole.MEMBER);

        when(healthProfileRepository.findByIdAndDeletedAtIsNull(99L)).thenReturn(Optional.of(profile));

        assertThrows(
                AccessDeniedException.class,
                () -> familySecurityUtil.checkCanReadHealthProfile(99L));
    }

    @Test
    void sharedPersonalProfile_activeFamilyScopesGrantLookup() {
        Family activeFamily = family(10L);
        Family otherFamily = family(20L);
        User profileOwner = User.builder()
                .email("owner@example.com")
                .fullName("Owner")
                .passwordHash("hash")
                .build();
        profileOwner.setId(2L);
        HealthProfile profile = profile(99L, null, profileOwner);
        FamilyRequestContext.set(activeFamily.getId(), FamilyRole.MEMBER);

        when(healthProfileRepository.findByIdAndDeletedAtIsNull(99L)).thenReturn(Optional.of(profile));
        when(familyMemberRepository.findAllByUserIdWithFamily(1L))
                .thenReturn(List.of(member(activeFamily, currentUser), member(otherFamily, currentUser)));
        when(profilePrivacyGrantRepository
                .existsByProfileIdAndFamilyIdAndRevokedAtIsNull(99L, 10L))
                .thenReturn(true);

        assertDoesNotThrow(() -> familySecurityUtil.checkCanReadHealthProfile(99L));
    }

    @Test
    void sharedPersonalProfile_activeFamilyDoesNotUseGrantFromOtherFamily() {
        Family activeFamily = family(10L);
        Family otherFamily = family(20L);
        User profileOwner = User.builder()
                .email("owner@example.com")
                .fullName("Owner")
                .passwordHash("hash")
                .build();
        profileOwner.setId(2L);
        HealthProfile profile = profile(99L, null, profileOwner);
        FamilyRequestContext.set(activeFamily.getId(), FamilyRole.MEMBER);

        when(healthProfileRepository.findByIdAndDeletedAtIsNull(99L)).thenReturn(Optional.of(profile));
        when(familyMemberRepository.findAllByUserIdWithFamily(1L))
                .thenReturn(List.of(member(activeFamily, currentUser), member(otherFamily, currentUser)));
        when(profilePrivacyGrantRepository
                .existsByProfileIdAndFamilyIdAndRevokedAtIsNull(99L, 10L))
                .thenReturn(false);

        assertThrows(
                AccessDeniedException.class,
                () -> familySecurityUtil.checkCanReadHealthProfile(99L));
    }

    @Test
    void familyProfilePair_deniesProfileFromDifferentFamilyEvenIfUserBelongsToBoth() {
        Family requestedFamily = family(10L);
        Family profileFamily = family(20L);
        HealthProfile profile = profile(99L, profileFamily, currentUser);

        when(familyMemberRepository.findByFamilyIdAndUserId(10L, 1L))
                .thenReturn(Optional.of(member(requestedFamily, currentUser)));
        when(familyMemberRepository.findByFamilyIdAndUserId(20L, 1L))
                .thenReturn(Optional.of(member(profileFamily, currentUser)));
        when(healthProfileRepository.findByIdAndDeletedAtIsNull(99L)).thenReturn(Optional.of(profile));

        assertThrows(
                AccessDeniedException.class,
                () -> familySecurityUtil.checkHealthProfileBelongsToFamily(99L, 10L));
    }

    @Test
    void sharedPersonalProfile_isReadableThroughActiveFamilyGrant() {
        Family family = family(10L);
        User profileOwner = User.builder()
                .email("owner@example.com")
                .fullName("Owner")
                .passwordHash("hash")
                .build();
        profileOwner.setId(2L);
        HealthProfile profile = profile(99L, null, profileOwner);

        when(healthProfileRepository.findByIdAndDeletedAtIsNull(99L)).thenReturn(Optional.of(profile));
        when(familyMemberRepository.findAllByUserIdWithFamily(1L))
                .thenReturn(java.util.List.of(member(family, currentUser)));
        when(profilePrivacyGrantRepository
                .existsByProfileIdAndFamilyIdInAndRevokedAtIsNull(99L, List.of(10L)))
                .thenReturn(true);

        assertDoesNotThrow(() -> familySecurityUtil.checkCanReadHealthProfile(99L));
    }

    @Test
    void personalProfileWithoutActiveGrant_isNotReadableByFamilyMember() {
        Family family = family(10L);
        User profileOwner = User.builder()
                .email("owner@example.com")
                .fullName("Owner")
                .passwordHash("hash")
                .build();
        profileOwner.setId(2L);
        HealthProfile profile = profile(99L, null, profileOwner);

        when(healthProfileRepository.findByIdAndDeletedAtIsNull(99L)).thenReturn(Optional.of(profile));
        when(familyMemberRepository.findAllByUserIdWithFamily(1L))
                .thenReturn(java.util.List.of(member(family, currentUser)));
        when(profilePrivacyGrantRepository
                .existsByProfileIdAndFamilyIdInAndRevokedAtIsNull(99L, List.of(10L)))
                .thenReturn(false);

        assertThrows(AccessDeniedException.class,
                () -> familySecurityUtil.checkCanReadHealthProfile(99L));
    }

    @Test
    void dependentProfile_memberCannotWrite() {
        Family family = family(10L);
        HealthProfile dependent = profile(99L, family, null);
        dependent.setIsChild(true);

        when(healthProfileRepository.findByIdAndDeletedAtIsNull(99L)).thenReturn(Optional.of(dependent));
        when(familyMemberRepository.findByFamilyIdAndUserId(10L, 1L))
                .thenReturn(Optional.of(member(family, currentUser)));

        assertThrows(
                AccessDeniedException.class,
                () -> familySecurityUtil.checkCanWriteHealthProfile(99L));
    }

    @Test
    void dependentProfile_adminCanWrite() {
        Family family = family(10L);
        HealthProfile dependent = profile(99L, family, null);
        dependent.setIsChild(true);
        FamilyMember admin = member(family, currentUser);
        admin.setRole(FamilyRole.ADMIN);

        when(healthProfileRepository.findByIdAndDeletedAtIsNull(99L)).thenReturn(Optional.of(dependent));
        when(familyMemberRepository.findByFamilyIdAndUserId(10L, 1L))
                .thenReturn(Optional.of(admin));

        assertDoesNotThrow(() -> familySecurityUtil.checkCanWriteHealthProfile(99L));
    }

    @Test
    void checkCanReadHealthProfileInFamily_rejectsDifferentFamilyEvenWhenMemberBelongsToBoth() {
        Family requestedFamily = family(10L);
        Family profileFamily = family(20L);
        User profileOwner = User.builder()
                .email("owner@example.com")
                .fullName("Owner")
                .passwordHash("hash")
                .build();
        profileOwner.setId(2L);
        HealthProfile profile = profile(99L, profileFamily, profileOwner);

        when(familyMemberRepository.findByFamilyIdAndUserId(10L, 1L))
                .thenReturn(Optional.of(member(requestedFamily, currentUser)));
        when(healthProfileRepository.findByIdAndDeletedAtIsNull(99L)).thenReturn(Optional.of(profile));

        assertThrows(AccessDeniedException.class,
                () -> familySecurityUtil.checkCanReadHealthProfileInFamily(99L, 10L));
    }

    private Family family(Long id) {
        Family family = Family.builder()
                .name("Family " + id)
                .owner(currentUser)
                .build();
        family.setId(id);
        return family;
    }

    private FamilyMember member(Family family, User user) {
        return FamilyMember.builder()
                .family(family)
                .user(user)
                .role(FamilyRole.MEMBER)
                .build();
    }

    private HealthProfile profile(Long id, Family family, User user) {
        HealthProfile profile = HealthProfile.builder()
                .family(family)
                .user(user)
                .fullName("Child")
                .dateOfBirth(LocalDate.of(2020, 1, 1))
                .gender(com.medicare.backend.features.auth.enums.Gender.OTHER)
                .build();
        profile.setId(id);
        return profile;
    }
}
