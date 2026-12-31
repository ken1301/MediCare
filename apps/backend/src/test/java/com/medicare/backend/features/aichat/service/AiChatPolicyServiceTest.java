package com.medicare.backend.features.aichat.service;

import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.features.aichat.entity.AiChatConsent;
import com.medicare.backend.features.aichat.entity.AiChatSession;
import com.medicare.backend.features.aichat.enums.AiChatConsentPurpose;
import com.medicare.backend.features.aichat.enums.AiChatDataCategory;
import com.medicare.backend.features.aichat.enums.ChatMode;
import com.medicare.backend.features.aichat.exception.AiChatContextMismatchException;
import com.medicare.backend.features.aichat.repository.AiChatConsentRepository;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.family.context.FamilyRequestContext;
import com.medicare.backend.features.family.entity.Family;
import com.medicare.backend.features.family.util.FamilySecurityUtil;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.time.Instant;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AiChatPolicyServiceTest {

    @Mock
    private FamilySecurityUtil familySecurityUtil;
    @Mock
    private AiChatConsentRepository consentRepository;
    @InjectMocks
    private AiChatPolicyService policyService;

    @AfterEach
    void clearFamilyContext() {
        FamilyRequestContext.clear();
    }

    @Test
    void generalModeUsesValidatedFamilyScopeWithoutProfileOrFamilyRepositoryReads() {
        User user = user(1L, Role.USER);
        FamilyRequestContext.set(70L, null);
        AiChatConsent messageGrant = consent(101L, AiChatConsentPurpose.AI_CHAT_MESSAGE_PROCESSING,
                Set.of(), "ai-chat-notice.v1");
        when(consentRepository
                .findFirstByGrantorIdAndPurposeAndSubjectProfileIdAndFamilyIdAndNoticeVersionAndRevokedAtIsNullAndExpiresAtAfterOrderByGrantedAtDesc(
                        eq(1L), eq(AiChatConsentPurpose.AI_CHAT_MESSAGE_PROCESSING), isNull(), eq(70L), eq("ai-chat-notice.v1"), any(Instant.class)))
                .thenReturn(Optional.of(messageGrant));

        AiChatAuthorization authorization = policyService.authorizeRequest(user, ChatMode.GENERAL, null);

        assertEquals(70L, authorization.familyId());
        assertEquals(null, authorization.profile());
        verifyNoInteractions(familySecurityUtil);
    }

    @Test
    void generalModeRequiresActiveMessageGrantAndCannotUseLegacyConsentGiven() {
        User user = user(2L, Role.USER);
        when(consentRepository
                .findFirstByGrantorIdAndPurposeAndSubjectProfileIdAndFamilyIdAndNoticeVersionAndRevokedAtIsNullAndExpiresAtAfterOrderByGrantedAtDesc(
                        eq(2L), eq(AiChatConsentPurpose.AI_CHAT_MESSAGE_PROCESSING), isNull(), isNull(), eq("ai-chat-notice.v1"), any(Instant.class)))
                .thenReturn(Optional.empty());

        assertThrows(AccessDeniedException.class,
                () -> policyService.authorizeRequest(user, ChatMode.GENERAL, null));

        verify(familySecurityUtil, never()).checkCanReadHealthProfile(any(Long.class));
    }

    @Test
    void oldNoticeConsentCannotAuthorizeCurrentChat() {
        User user = user(22L, Role.USER);

        assertThrows(AccessDeniedException.class,
                () -> policyService.authorizeRequest(user, ChatMode.GENERAL, null));

        verify(consentRepository)
                .findFirstByGrantorIdAndPurposeAndSubjectProfileIdAndFamilyIdAndNoticeVersionAndRevokedAtIsNullAndExpiresAtAfterOrderByGrantedAtDesc(
                        eq(22L), eq(AiChatConsentPurpose.AI_CHAT_MESSAGE_PROCESSING),
                        isNull(), isNull(), eq("ai-chat-notice.v1"), any(Instant.class));
    }

    @Test
    void profileModeRequiresOwnReadableProfileAndBothActivePurposeGrants() {
        User user = user(3L, Role.USER);
        HealthProfile profile = new HealthProfile();
        profile.setId(30L);
        profile.setUser(user);
        profile.setIsChild(false);
        AiChatConsent messageGrant = consent(111L, AiChatConsentPurpose.AI_CHAT_MESSAGE_PROCESSING,
                Set.of(), "ai-chat-notice.v1");
        AiChatConsent profileGrant = consent(112L, AiChatConsentPurpose.AI_CHAT_PROFILE_CONTEXT,
                Set.of(AiChatDataCategory.BASIC_HEALTH), "ai-chat-notice.v1");
        when(familySecurityUtil.checkCanReadHealthProfile(30L)).thenReturn(profile);
        when(consentRepository
                .findFirstByGrantorIdAndPurposeAndSubjectProfileIdAndFamilyIdAndNoticeVersionAndRevokedAtIsNullAndExpiresAtAfterOrderByGrantedAtDesc(
                        eq(3L), eq(AiChatConsentPurpose.AI_CHAT_PROFILE_CONTEXT), eq(30L), isNull(), eq("ai-chat-notice.v1"), any(Instant.class)))
                .thenReturn(Optional.of(profileGrant));
        when(consentRepository
                .findFirstByGrantorIdAndPurposeAndSubjectProfileIdAndFamilyIdAndNoticeVersionAndRevokedAtIsNullAndExpiresAtAfterOrderByGrantedAtDesc(
                        eq(3L), eq(AiChatConsentPurpose.AI_CHAT_MESSAGE_PROCESSING), isNull(), isNull(), eq("ai-chat-notice.v1"), any(Instant.class)))
                .thenReturn(Optional.of(messageGrant));

        AiChatAuthorization authorization = policyService.authorizeRequest(user, ChatMode.PROFILE, 30L);

        assertEquals(30L, authorization.profile().getId());
        assertEquals(112L, authorization.profileConsent().getId());
        assertEquals(111L, authorization.messageConsent().getId());
        verify(familySecurityUtil).checkCanReadHealthProfile(30L);
    }

    @Test
    void profileModeDeniesDependentWithoutRepresentativePolicyBeforeConsentLookup() {
        User user = user(4L, Role.USER);
        HealthProfile dependent = new HealthProfile();
        dependent.setId(40L);
        dependent.setUser(null);
        dependent.setIsChild(true);
        when(familySecurityUtil.checkCanReadHealthProfile(40L)).thenReturn(dependent);

        assertThrows(AccessDeniedException.class,
                () -> policyService.authorizeRequest(user, ChatMode.PROFILE, 40L));

        verifyNoInteractions(consentRepository);
    }

    @Test
    void familyManagerCanGrantProfileModeForDependentInThatFamily() {
        User manager = user(7L, Role.USER);
        Family family = new Family();
        family.setId(70L);
        HealthProfile child = new HealthProfile();
        child.setId(41L);
        child.setUser(null);
        child.setIsChild(true);
        child.setFamily(family);
        when(familySecurityUtil.checkCanReadHealthProfile(41L)).thenReturn(child);

        assertEquals(70L, policyService.authorizeProfileGrant(manager, 41L));
        verify(familySecurityUtil).checkCanWriteHealthProfile(41L);
    }

    @Test
    void readOnlyFamilyMemberCannotSendDependentProfileToAi() {
        User member = user(8L, Role.USER);
        Family family = new Family();
        family.setId(70L);
        HealthProfile child = new HealthProfile();
        child.setId(42L);
        child.setUser(null);
        child.setIsChild(true);
        child.setFamily(family);
        when(familySecurityUtil.checkCanReadHealthProfile(42L)).thenReturn(child);
        doThrow(new AccessDeniedException("read only"))
                .when(familySecurityUtil).checkCanWriteHealthProfile(42L);

        assertThrows(AccessDeniedException.class,
                () -> policyService.authorizeRequest(member, ChatMode.PROFILE, 42L));
        assertThrows(AccessDeniedException.class,
                () -> policyService.authorizeProfileGrant(member, 42L));
        verifyNoInteractions(consentRepository);
    }

    @Test
    void familyManagerCanGrantAChildProfileKeptUnderTheirOwnAccount() {
        // The seeded demo child (Be Na) is stored with the parent's user id.
        User parent = user(11L, Role.USER);
        Family family = new Family();
        family.setId(1L);
        HealthProfile child = new HealthProfile();
        child.setId(7L);
        child.setUser(parent);
        child.setIsChild(true);
        child.setFamily(family);
        when(familySecurityUtil.checkCanReadHealthProfile(7L)).thenReturn(child);

        assertEquals(1L, policyService.authorizeProfileGrant(parent, 7L));
        verify(familySecurityUtil).checkCanWriteHealthProfile(7L);
    }

    @Test
    void childProfileUnderOwnAccountStillNeedsWriteAccess() {
        User parent = user(12L, Role.USER);
        Family family = new Family();
        family.setId(1L);
        HealthProfile child = new HealthProfile();
        child.setId(8L);
        child.setUser(parent);
        child.setIsChild(true);
        child.setFamily(family);
        when(familySecurityUtil.checkCanReadHealthProfile(8L)).thenReturn(child);
        doThrow(new AccessDeniedException("read only"))
                .when(familySecurityUtil).checkCanWriteHealthProfile(8L);

        assertThrows(AccessDeniedException.class,
                () -> policyService.authorizeProfileGrant(parent, 8L));
    }

    @Test
    void childProfileUnderAnotherAccountIsNeverGrantable() {
        User user = user(13L, Role.USER);
        User other = user(14L, Role.USER);
        Family family = new Family();
        family.setId(1L);
        HealthProfile child = new HealthProfile();
        child.setId(9L);
        child.setUser(other);
        child.setIsChild(true);
        child.setFamily(family);
        when(familySecurityUtil.checkCanReadHealthProfile(9L)).thenReturn(child);

        assertThrows(AccessDeniedException.class,
                () -> policyService.authorizeProfileGrant(user, 9L));
        verify(familySecurityUtil, never()).checkCanWriteHealthProfile(any(Long.class));
    }

    @Test
    void anotherAdultsOwnProfileIsNeverGrantable() {
        User user = user(9L, Role.USER);
        User other = user(10L, Role.USER);
        HealthProfile profile = new HealthProfile();
        profile.setId(43L);
        profile.setUser(other);
        profile.setIsChild(false);
        when(familySecurityUtil.checkCanReadHealthProfile(43L)).thenReturn(profile);

        assertThrows(AccessDeniedException.class,
                () -> policyService.authorizeProfileGrant(user, 43L));
        verify(familySecurityUtil, never()).checkCanWriteHealthProfile(any(Long.class));
    }

    @Test
    void nonUserRoleCannotAuthorizeAnyMode() {
        User doctor = user(5L, Role.DOCTOR);

        assertThrows(AccessDeniedException.class,
                () -> policyService.authorizeRequest(doctor, ChatMode.GENERAL, null));

        verifyNoInteractions(familySecurityUtil, consentRepository);
    }

    @Test
    void modeAndProfileMustBeBoundCorrectly() {
        assertThrows(BadRequestException.class,
                () -> policyService.validateModeAndProfile(ChatMode.GENERAL, 99L));
        assertThrows(BadRequestException.class,
                () -> policyService.validateModeAndProfile(ChatMode.PROFILE, null));
    }

    @Test
    void revokedOrLegacySessionCannotAuthorizeHistoryRead() {
        User user = user(6L, Role.USER);
        AiChatSession legacy = AiChatSession.builder().status("LEGACY").mode("LEGACY").build();
        assertThrows(AiChatContextMismatchException.class, () -> policyService.authorizeSession(user, legacy));

        AiChatSession revoked = AiChatSession.builder().status("REVOKED").mode("GENERAL").build();
        assertThrows(AiChatContextMismatchException.class, () -> policyService.authorizeSession(user, revoked));

        verifyNoInteractions(consentRepository, familySecurityUtil);
    }

    @Test
    void activeGeneralSessionWithoutProfileConsentIsAuthorized() {
        User user = user(11L, Role.USER);
        AiChatConsent messageGrant = consent(121L, AiChatConsentPurpose.AI_CHAT_MESSAGE_PROCESSING,
                Set.of(), "ai-chat-notice.v1");
        when(consentRepository
                .findFirstByGrantorIdAndPurposeAndSubjectProfileIdAndFamilyIdAndNoticeVersionAndRevokedAtIsNullAndExpiresAtAfterOrderByGrantedAtDesc(
                        eq(11L), eq(AiChatConsentPurpose.AI_CHAT_MESSAGE_PROCESSING), isNull(), isNull(), eq("ai-chat-notice.v1"), any(Instant.class)))
                .thenReturn(Optional.of(messageGrant));
        AiChatSession session = AiChatSession.builder()
                .status("ACTIVE")
                .mode("GENERAL")
                .messageConsent(messageGrant)
                .noticeVersion("ai-chat-notice.v1")
                .build();

        AiChatAuthorization authorization = policyService.authorizeSession(user, session);

        assertEquals(ChatMode.GENERAL, authorization.mode());
        assertEquals(null, authorization.profileConsent());
    }

    @Test
    void profileSessionStillNeedsTheSameProfileConsent() {
        User user = user(12L, Role.USER);
        HealthProfile profile = new HealthProfile();
        profile.setId(31L);
        profile.setUser(user);
        profile.setIsChild(false);
        AiChatConsent messageGrant = consent(131L, AiChatConsentPurpose.AI_CHAT_MESSAGE_PROCESSING,
                Set.of(), "ai-chat-notice.v1");
        AiChatConsent profileGrant = consent(132L, AiChatConsentPurpose.AI_CHAT_PROFILE_CONTEXT,
                Set.of(AiChatDataCategory.MEDICATION_SCHEDULE), "ai-chat-notice.v1");
        when(familySecurityUtil.checkCanReadHealthProfile(31L)).thenReturn(profile);
        when(consentRepository
                .findFirstByGrantorIdAndPurposeAndSubjectProfileIdAndFamilyIdAndNoticeVersionAndRevokedAtIsNullAndExpiresAtAfterOrderByGrantedAtDesc(
                        eq(12L), eq(AiChatConsentPurpose.AI_CHAT_PROFILE_CONTEXT), eq(31L), isNull(), eq("ai-chat-notice.v1"), any(Instant.class)))
                .thenReturn(Optional.of(profileGrant));
        when(consentRepository
                .findFirstByGrantorIdAndPurposeAndSubjectProfileIdAndFamilyIdAndNoticeVersionAndRevokedAtIsNullAndExpiresAtAfterOrderByGrantedAtDesc(
                        eq(12L), eq(AiChatConsentPurpose.AI_CHAT_MESSAGE_PROCESSING), isNull(), isNull(), eq("ai-chat-notice.v1"), any(Instant.class)))
                .thenReturn(Optional.of(messageGrant));
        AiChatSession withoutProfileConsent = AiChatSession.builder()
                .status("ACTIVE")
                .mode("PROFILE")
                .subjectProfile(profile)
                .messageConsent(messageGrant)
                .noticeVersion("ai-chat-notice.v1")
                .build();

        assertThrows(AiChatContextMismatchException.class,
                () -> policyService.authorizeSession(user, withoutProfileConsent));
    }

    @Test
    void agentModeNeedsBothConsents() {
        User user = user(15L, Role.USER);
        HealthProfile profile = ownProfile(user, 50L);
        when(familySecurityUtil.checkCanReadHealthProfile(50L)).thenReturn(profile);
        AiChatConsent agentGrant = consent(151L, AiChatConsentPurpose.AI_AGENT_ASSIST,
                Set.of(AiChatDataCategory.MEDICATION_LOG), "ai-chat-notice.v1");
        AiChatConsent messageGrant = consent(152L, AiChatConsentPurpose.AI_CHAT_MESSAGE_PROCESSING,
                Set.of(), "ai-chat-notice.v1");

        assertThrows(AccessDeniedException.class,
                () -> policyService.authorizeRequest(user, ChatMode.AGENT, 50L));

        activeConsent(user, AiChatConsentPurpose.AI_AGENT_ASSIST, 50L, Optional.of(agentGrant));
        activeConsent(user, AiChatConsentPurpose.AI_CHAT_MESSAGE_PROCESSING, null, Optional.empty());
        assertThrows(AccessDeniedException.class,
                () -> policyService.authorizeRequest(user, ChatMode.AGENT, 50L));

        activeConsent(user, AiChatConsentPurpose.AI_CHAT_MESSAGE_PROCESSING, null, Optional.of(messageGrant));
        AiChatAuthorization authorization = policyService.authorizeRequest(user, ChatMode.AGENT, 50L);
        assertEquals(151L, authorization.profileConsent().getId());
        assertEquals(152L, authorization.messageConsent().getId());

        AiChatSession session = AiChatSession.builder().status("ACTIVE").mode("AGENT").subjectProfile(profile)
                .messageConsent(messageGrant).profileConsent(agentGrant).noticeVersion("ai-chat-notice.v1").build();
        assertEquals(ChatMode.AGENT, policyService.authorizeSession(user, session).mode());
    }

    @Test
    void profileConsentDoesNotOpenAgent() {
        User user = user(16L, Role.USER);
        HealthProfile profile = ownProfile(user, 51L);
        when(familySecurityUtil.checkCanReadHealthProfile(51L)).thenReturn(profile);

        assertThrows(AccessDeniedException.class,
                () -> policyService.authorizeRequest(user, ChatMode.AGENT, 51L));

        // Only the agent purpose is looked up; a PROFILE_CONTEXT grant is never accepted in its place.
        verify(consentRepository)
                .findFirstByGrantorIdAndPurposeAndSubjectProfileIdAndFamilyIdAndNoticeVersionAndRevokedAtIsNullAndExpiresAtAfterOrderByGrantedAtDesc(
                        eq(16L), eq(AiChatConsentPurpose.AI_AGENT_ASSIST), eq(51L), isNull(),
                        eq("ai-chat-notice.v1"), any(Instant.class));
        org.mockito.Mockito.verifyNoMoreInteractions(consentRepository);
    }

    @Test
    void readOnlyDependentCannotOpenAgent() {
        User member = user(17L, Role.USER);
        Family family = new Family();
        family.setId(70L);
        HealthProfile child = new HealthProfile();
        child.setId(52L);
        child.setIsChild(true);
        child.setFamily(family);
        when(familySecurityUtil.checkCanReadHealthProfile(52L)).thenReturn(child);
        doThrow(new AccessDeniedException("read only"))
                .when(familySecurityUtil).checkCanWriteHealthProfile(52L);

        assertThrows(AccessDeniedException.class,
                () -> policyService.authorizeRequest(member, ChatMode.AGENT, 52L));
        verifyNoInteractions(consentRepository);
    }

    @Test
    void agentModeNeedsAProfile() {
        assertThrows(BadRequestException.class,
                () -> policyService.validateModeAndProfile(ChatMode.AGENT, null));
    }

    private HealthProfile ownProfile(User user, Long id) {
        HealthProfile profile = new HealthProfile();
        profile.setId(id);
        profile.setUser(user);
        profile.setIsChild(false);
        return profile;
    }

    private void activeConsent(
            User user, AiChatConsentPurpose purpose, Long profileId, Optional<AiChatConsent> consent) {
        when(consentRepository
                .findFirstByGrantorIdAndPurposeAndSubjectProfileIdAndFamilyIdAndNoticeVersionAndRevokedAtIsNullAndExpiresAtAfterOrderByGrantedAtDesc(
                        eq(user.getId()), eq(purpose), profileId == null ? isNull() : eq(profileId), isNull(),
                        eq("ai-chat-notice.v1"), any(Instant.class)))
                .thenReturn(consent);
    }

    private User user(Long id, Role role) {
        User user = User.builder().email("u" + id + "@example.test").fullName("User").role(role).build();
        user.setId(id);
        return user;
    }

    private AiChatConsent consent(
            Long id,
            AiChatConsentPurpose purpose,
            Set<AiChatDataCategory> categories,
            String noticeVersion) {
        AiChatConsent consent = AiChatConsent.builder()
                .purpose(purpose)
                .dataCategories(categories)
                .noticeVersion(noticeVersion)
                .build();
        consent.setId(id);
        return consent;
    }
}
