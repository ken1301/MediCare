package com.medicare.backend.features.family.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.medicare.backend.core.exception.ResourceNotFoundException;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.repository.UserRepository;
import com.medicare.backend.features.family.entity.Family;
import com.medicare.backend.features.family.entity.FamilyMember;
import com.medicare.backend.features.family.enums.FamilyRole;
import com.medicare.backend.features.family.context.FamilyRequestContext;
import com.medicare.backend.features.family.repository.FamilyMemberRepository;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import com.medicare.backend.features.healthprofile.repository.HealthProfileRepository;
import com.medicare.backend.features.healthprofile.repository.ProfilePrivacyGrantRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

@ExtendWith(MockitoExtension.class)
class FamilySecurityUtilTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private FamilyMemberRepository familyMemberRepository;

    @Mock
    private HealthProfileRepository healthProfileRepository;

    @Mock
    private ProfilePrivacyGrantRepository profilePrivacyGrantRepository;

    @InjectMocks
    private FamilySecurityUtil familySecurityUtil;

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        FamilyRequestContext.clear();
    }

    @Test
    void checkCanReadHealthProfile_rejectsDeletedProfile() {
        User currentUser = User.builder()
                .email("user@example.com")
                .passwordHash("hash")
                .fullName("User")
                .build();
        currentUser.setId(1L);

        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated("user@example.com", "token", List.of()));
        when(userRepository.findByEmail("user@example.com")).thenReturn(Optional.of(currentUser));
        when(healthProfileRepository.findByIdAndDeletedAtIsNull(55L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> familySecurityUtil.checkCanReadHealthProfile(55L));

        verifyNoInteractions(familyMemberRepository);
    }

    @Test
    void getCurrentUser_rejectsUnauthenticatedPrincipalBeforeUserLookup() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("user@example.com", "token"));

        assertThrows(com.medicare.backend.core.exception.UnauthorizedException.class,
                () -> familySecurityUtil.getCurrentUser());

        verifyNoInteractions(userRepository);
    }

    @Test
    void checkCanReadHealthProfile_ownerAllowed_withoutGrantLookup() {
        User owner = user(1L, "owner@example.com");
        HealthProfile profile = personalProfile(owner);
        authenticate(owner.getEmail());
        when(userRepository.findByEmail(owner.getEmail())).thenReturn(Optional.of(owner));
        when(healthProfileRepository.findByIdAndDeletedAtIsNull(10L)).thenReturn(Optional.of(profile));

        assertDoesNotThrow(() -> familySecurityUtil.checkCanReadHealthProfile(10L));

        verifyNoInteractions(profilePrivacyGrantRepository);
    }

    @Test
    void checkCanReadHealthProfile_nonOwnerWithoutActiveGrant_denied() {
        User viewer = user(1L, "viewer@example.com");
        User owner = user(2L, "owner@example.com");
        Family family1 = family(100L);
        Family family2 = family(200L);
        HealthProfile profile = personalProfile(owner);
        authenticate(viewer.getEmail());
        when(userRepository.findByEmail(viewer.getEmail())).thenReturn(Optional.of(viewer));
        when(healthProfileRepository.findByIdAndDeletedAtIsNull(10L)).thenReturn(Optional.of(profile));
        when(familyMemberRepository.findAllByUserIdWithFamily(viewer.getId()))
                .thenReturn(List.of(membership(family1, viewer), membership(family2, viewer)));
        when(profilePrivacyGrantRepository.existsByProfileIdAndFamilyIdInAndRevokedAtIsNull(10L, List.of(100L, 200L)))
                .thenReturn(false);

        assertThrows(org.springframework.security.access.AccessDeniedException.class,
                () -> familySecurityUtil.checkCanReadHealthProfile(10L));

        verify(profilePrivacyGrantRepository, times(1))
                .existsByProfileIdAndFamilyIdInAndRevokedAtIsNull(10L, List.of(100L, 200L));
        verify(profilePrivacyGrantRepository, never())
                .existsByProfileIdAndFamilyIdAndRevokedAtIsNull(anyLong(), anyLong());
    }

    @Test
    void checkCanReadHealthProfile_nonOwnerWithActiveGrant_allowed() {
        User viewer = user(1L, "viewer@example.com");
        User owner = user(2L, "owner@example.com");
        Family family1 = family(100L);
        Family family2 = family(200L);
        HealthProfile profile = personalProfile(owner);
        authenticate(viewer.getEmail());
        when(userRepository.findByEmail(viewer.getEmail())).thenReturn(Optional.of(viewer));
        when(healthProfileRepository.findByIdAndDeletedAtIsNull(10L)).thenReturn(Optional.of(profile));
        when(familyMemberRepository.findAllByUserIdWithFamily(viewer.getId()))
                .thenReturn(List.of(membership(family1, viewer), membership(family2, viewer)));
        when(profilePrivacyGrantRepository.existsByProfileIdAndFamilyIdInAndRevokedAtIsNull(10L, List.of(100L, 200L)))
                .thenReturn(true);

        assertDoesNotThrow(() -> familySecurityUtil.checkCanReadHealthProfile(10L));

        verify(profilePrivacyGrantRepository, times(1))
                .existsByProfileIdAndFamilyIdInAndRevokedAtIsNull(10L, List.of(100L, 200L));
        verify(profilePrivacyGrantRepository, never())
                .existsByProfileIdAndFamilyIdAndRevokedAtIsNull(anyLong(), anyLong());
    }

    @Test
    void checkCanReadHealthProfile_nonOwnerNoFamilies_deniedWithoutQuery() {
        User viewer = user(1L, "viewer@example.com");
        User owner = user(2L, "owner@example.com");
        HealthProfile profile = personalProfile(owner);
        authenticate(viewer.getEmail());
        when(userRepository.findByEmail(viewer.getEmail())).thenReturn(Optional.of(viewer));
        when(healthProfileRepository.findByIdAndDeletedAtIsNull(10L)).thenReturn(Optional.of(profile));
        when(familyMemberRepository.findAllByUserIdWithFamily(viewer.getId()))
                .thenReturn(List.of());

        assertThrows(org.springframework.security.access.AccessDeniedException.class,
                () -> familySecurityUtil.checkCanReadHealthProfile(10L));

        verify(profilePrivacyGrantRepository, never())
                .existsByProfileIdAndFamilyIdInAndRevokedAtIsNull(anyLong(), anyCollection());
        verify(profilePrivacyGrantRepository, never())
                .existsByProfileIdAndFamilyIdAndRevokedAtIsNull(anyLong(), anyLong());
    }


    @Test
    void checkCanReadHealthProfile_loadedProfileAndPrincipal_reuseWithoutRepositoryQueries() {
        User user = user(1L, "user@example.com");
        HealthProfile profile = personalProfile(user);

        assertDoesNotThrow(() -> familySecurityUtil.checkCanReadHealthProfile(profile, user));

        verifyNoInteractions(userRepository, healthProfileRepository, familyMemberRepository, profilePrivacyGrantRepository);
    }
    @Test
    void checkCanReadHealthProfileInFamily_reusesLoadedProfileWithoutProfileQuery() {
        User user = user(1L, "user@example.com");
        Family family = family(100L);
        HealthProfile profile = dependentProfile(family);
        profile.setId(10L);
        authenticate(user.getEmail());
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(familyMemberRepository.findByFamilyIdAndUserId(100L, 1L))
                .thenReturn(Optional.of(membership(family, user)));

        assertDoesNotThrow(() -> familySecurityUtil.checkCanReadHealthProfileInFamily(profile, 100L));

        verify(userRepository, times(1)).findByEmail(user.getEmail());

        verifyNoInteractions(healthProfileRepository, profilePrivacyGrantRepository);
    }
    @Test
    void checkCanWriteHealthProfile_personalOwner_allowed() {
        User owner = user(1L, "owner@example.com");
        authenticate(owner.getEmail());
        when(userRepository.findByEmail(owner.getEmail())).thenReturn(Optional.of(owner));
        when(healthProfileRepository.findByIdAndDeletedAtIsNull(10L))
                .thenReturn(Optional.of(personalProfile(owner)));

        assertDoesNotThrow(() -> familySecurityUtil.checkCanWriteHealthProfile(10L));
    }

    @Test
    void checkCanWriteHealthProfile_dependentOwner_allowed() {
        User user = user(1L, "user@example.com");
        Family family = family(100L);
        authenticate(user.getEmail());
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(healthProfileRepository.findByIdAndDeletedAtIsNull(10L))
                .thenReturn(Optional.of(dependentProfile(family)));
        when(familyMemberRepository.findByFamilyIdAndUserId(100L, 1L))
                .thenReturn(Optional.of(membership(family, user, FamilyRole.OWNER)));

        assertDoesNotThrow(() -> familySecurityUtil.checkCanWriteHealthProfile(10L));
    }

    @Test
    void checkCanWriteHealthProfile_dependentAdmin_allowed() {
        User user = user(1L, "user@example.com");
        Family family = family(100L);
        authenticate(user.getEmail());
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(healthProfileRepository.findByIdAndDeletedAtIsNull(10L))
                .thenReturn(Optional.of(dependentProfile(family)));
        when(familyMemberRepository.findByFamilyIdAndUserId(100L, 1L))
                .thenReturn(Optional.of(membership(family, user, FamilyRole.ADMIN)));

        assertDoesNotThrow(() -> familySecurityUtil.checkCanWriteHealthProfile(10L));
    }

    @Test
    void checkCanWriteHealthProfile_dependentMember_denied() {
        User user = user(1L, "user@example.com");
        Family family = family(100L);
        authenticate(user.getEmail());
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(healthProfileRepository.findByIdAndDeletedAtIsNull(10L))
                .thenReturn(Optional.of(dependentProfile(family)));
        when(familyMemberRepository.findByFamilyIdAndUserId(100L, 1L))
                .thenReturn(Optional.of(membership(family, user, FamilyRole.MEMBER)));

        assertThrows(org.springframework.security.access.AccessDeniedException.class,
                () -> familySecurityUtil.checkCanWriteHealthProfile(10L));
    }

    @Test
    void checkCanWriteHealthProfile_dependentActiveFamilyMismatch_denied() {
        User user = user(1L, "user@example.com");
        Family family = family(100L);
        authenticate(user.getEmail());
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(healthProfileRepository.findByIdAndDeletedAtIsNull(10L))
                .thenReturn(Optional.of(dependentProfile(family)));
        FamilyRequestContext.set(200L, FamilyRole.OWNER);

        assertThrows(org.springframework.security.access.AccessDeniedException.class,
                () -> familySecurityUtil.checkCanWriteHealthProfile(10L));
        verifyNoInteractions(familyMemberRepository);
    }

    @Test
    void getCurrentUser_withoutAuthentication_deniedCleanly() {
        SecurityContextHolder.clearContext();

        assertThrows(com.medicare.backend.core.exception.UnauthorizedException.class,
                () -> familySecurityUtil.getCurrentUser());
        verifyNoInteractions(userRepository);
    }

    @Test
    void getFamilyIdsForProfile_removesDuplicateFamilyIdsFromLegacyMemberships() {
        User owner = user(2L, "owner@example.com");
        Family familyOne = family(100L);
        Family familyTwo = family(200L);
        HealthProfile profile = personalProfile(owner);
        when(familyMemberRepository.findAllByUserIdWithFamily(2L)).thenReturn(List.of(
                membership(familyOne, owner),
                membership(familyOne, owner),
                membership(familyTwo, owner)));

        assertEquals(List.of(100L, 200L), familySecurityUtil.getFamilyIdsForProfile(profile));
    }

    @Test
    void checkCanReadHealthProfile_nullId_deniedWithoutRepositoryLookup() {
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
                () -> familySecurityUtil.checkCanReadHealthProfile(null));
        verifyNoInteractions(userRepository, healthProfileRepository);
    }

    @Test
    void nonPositiveIds_failClosedWithoutRepositoryLookup() {
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
                () -> familySecurityUtil.checkUserBelongsToFamily(0L));
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
                () -> familySecurityUtil.checkCanReadHealthProfile(-1L));
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
                () -> familySecurityUtil.checkCanWriteHealthProfile(0L));
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
                () -> familySecurityUtil.checkCanReadHealthProfileInFamily(0L, 1L));
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
                () -> familySecurityUtil.checkHealthProfileBelongsToFamily(1L, 0L));
        verifyNoInteractions(userRepository, familyMemberRepository, healthProfileRepository, profilePrivacyGrantRepository);
    }

    @Test
    void checkCanReadHealthProfile_familyMismatch_doesNotExposeInternalIds() {
        User viewer = user(1L, "viewer@example.com");
        Family family = family(100L);
        HealthProfile profile = dependentProfile(family);
        authenticate(viewer.getEmail());
        when(userRepository.findByEmail(viewer.getEmail())).thenReturn(Optional.of(viewer));
        when(healthProfileRepository.findByIdAndDeletedAtIsNull(10L)).thenReturn(Optional.of(profile));
        when(familyMemberRepository.findByFamilyIdAndUserId(100L, 1L)).thenReturn(Optional.empty());

        org.springframework.security.access.AccessDeniedException exception = assertThrows(
                org.springframework.security.access.AccessDeniedException.class,
                () -> familySecurityUtil.checkCanReadHealthProfile(10L));

        org.junit.jupiter.api.Assertions.assertFalse(exception.getMessage().contains("ProfileFamilyId"));
        org.junit.jupiter.api.Assertions.assertFalse(exception.getMessage().contains("UserId"));
        org.junit.jupiter.api.Assertions.assertFalse(exception.getMessage().contains("100"));
        org.junit.jupiter.api.Assertions.assertFalse(exception.getMessage().contains("1"));
    }

    @Test
    void checkHealthProfileBelongsToFamily_profileBelongsToFamily_profileRepositoryQueriedOnceAndAllowed() {
        User user = user(1L, "user@example.com");
        Family family = family(100L);
        HealthProfile profile = dependentProfile(family);
        authenticate(user.getEmail());

        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(familyMemberRepository.findByFamilyIdAndUserId(100L, 1L)).thenReturn(Optional.of(membership(family, user)));
        when(healthProfileRepository.findByIdAndDeletedAtIsNull(10L)).thenReturn(Optional.of(profile));

        assertDoesNotThrow(() -> familySecurityUtil.checkHealthProfileBelongsToFamily(10L, 100L));

        verify(healthProfileRepository, times(1)).findByIdAndDeletedAtIsNull(10L);
    }

    @Test
    void checkHealthProfileBelongsToFamily_profileBelongsToDifferentFamily_profileRepositoryQueriedOnceAndDenied() {
        User user = user(1L, "user@example.com");
        Family family1 = family(100L);
        Family family2 = family(200L);
        HealthProfile profile = dependentProfile(family2);
        authenticate(user.getEmail());

        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(familyMemberRepository.findByFamilyIdAndUserId(100L, 1L)).thenReturn(Optional.of(membership(family1, user)));
        when(familyMemberRepository.findByFamilyIdAndUserId(200L, 1L)).thenReturn(Optional.of(membership(family2, user)));
        when(healthProfileRepository.findByIdAndDeletedAtIsNull(10L)).thenReturn(Optional.of(profile));

        org.springframework.security.access.AccessDeniedException exception = assertThrows(
                org.springframework.security.access.AccessDeniedException.class,
                () -> familySecurityUtil.checkHealthProfileBelongsToFamily(10L, 100L));

        org.junit.jupiter.api.Assertions.assertEquals("Hồ sơ sức khỏe không thuộc gia đình này", exception.getMessage());
        verify(healthProfileRepository, times(1)).findByIdAndDeletedAtIsNull(10L);
    }
    private static User user(Long id, String email) {
        User user = User.builder()
                .email(email)
                .passwordHash("hash")
                .fullName("User")
                .build();
        user.setId(id);
        return user;
    }

    private static HealthProfile personalProfile(User owner) {
        HealthProfile profile = new HealthProfile();
        profile.setId(10L);
        profile.setUser(owner);
        profile.setFamily(null);
        return profile;
    }

    private static HealthProfile dependentProfile(Family family) {
        HealthProfile profile = new HealthProfile();
        profile.setUser(null);
        profile.setFamily(family);
        return profile;
    }

    private static Family family(Long id) {
        Family family = new Family();
        family.setId(id);
        return family;
    }

    private static FamilyMember membership(Family family, User user) {
        return membership(family, user, null);
    }

    private static FamilyMember membership(Family family, User user, FamilyRole role) {
        FamilyMember membership = new FamilyMember();
        membership.setFamily(family);
        membership.setUser(user);
        membership.setRole(role);
        return membership;
    }

    private void authenticate(String email) {
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(email, "token", List.of()));
    }
}
