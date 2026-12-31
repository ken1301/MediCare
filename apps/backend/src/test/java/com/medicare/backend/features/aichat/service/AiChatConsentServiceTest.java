package com.medicare.backend.features.aichat.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.core.exception.DuplicateResourceException;
import com.medicare.backend.core.exception.ResourceNotFoundException;
import com.medicare.backend.features.aichat.dto.request.AiChatConsentGrantRequest;
import com.medicare.backend.features.aichat.entity.AiChatConsent;
import com.medicare.backend.features.aichat.enums.AiChatConsentPurpose;
import com.medicare.backend.features.aichat.enums.AiChatDataCategory;
import com.medicare.backend.features.aichat.repository.AiChatConsentAuditRepository;
import com.medicare.backend.features.aichat.repository.AiChatConsentRepository;
import com.medicare.backend.features.aichat.repository.AiChatSessionRepository;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.family.context.FamilyRequestContext;
import com.medicare.backend.features.family.util.FamilySecurityUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AiChatConsentServiceTest {

    @Mock
    private FamilySecurityUtil familySecurityUtil;
    @Mock
    private AiChatPolicyService policyService;
    @Mock
    private AiChatConsentRepository consentRepository;
    @Mock
    private AiChatConsentAuditRepository auditRepository;
    @Mock
    private AiChatSessionRepository sessionRepository;
    @Spy
    private ObjectMapper objectMapper = new ObjectMapper();
    @InjectMocks
    private AiChatConsentService service;

    private User user;

    @BeforeEach
    void setUp() {
        FamilyRequestContext.clear();
        user = User.builder().email("user@example.test").fullName("User").role(Role.USER).build();
        user.setId(7L);
        when(familySecurityUtil.getCurrentUser()).thenReturn(user);
    }

    @AfterEach
    void clearFamilyContext() {
        FamilyRequestContext.clear();
    }

    @Test
    void grant_persistsOnlyConsentMetadataWithTwentyFourHourExpiryAndSupportsExactReplay() {
        AiChatConsentGrantRequest request = messageConsentRequest("ai-chat-notice.v1");
        AtomicReference<AiChatConsent> persisted = new AtomicReference<>();
        when(consentRepository.findByGrantorIdAndRequestKeyHash(eq(7L), anyString()))
                .thenReturn(Optional.empty())
                .thenAnswer(invocation -> Optional.ofNullable(persisted.get()));
        when(consentRepository.saveAndFlush(any(AiChatConsent.class))).thenAnswer(invocation -> {
            AiChatConsent consent = invocation.getArgument(0);
            consent.setId(23L);
            persisted.set(consent);
            return consent;
        });

        var created = service.grant(request, "request-1");
        var replay = service.grant(request, "request-1");

        assertEquals(false, created.replayed());
        assertEquals(true, replay.replayed());
        assertEquals(23L, created.consent().getId());
        assertEquals(Duration.ofHours(24), Duration.between(
                created.consent().getGrantedAt(), created.consent().getExpiresAt()));
        assertEquals(AiChatConsentPurpose.AI_CHAT_MESSAGE_PROCESSING, created.consent().getPurpose());
        assertEquals(null, created.consent().getProfileId());
        assertEquals(Set.of(), created.consent().getDataCategories());
        verify(consentRepository).saveAndFlush(any(AiChatConsent.class));
        verify(auditRepository).save(any());
        verifyNoInteractions(policyService, sessionRepository);
    }

    @Test
    void grant_rejectsClientNoticeVersionThatIsNotTheConfiguredCurrentNotice() {
        assertThrows(BadRequestException.class,
                () -> service.grant(messageConsentRequest("old-notice"), "request-2"));

        verify(consentRepository, never()).saveAndFlush(any());
        verifyNoInteractions(policyService, auditRepository, sessionRepository);
    }

    @Test
    void consentOperationsRejectDoctorAndAdminPrincipals() {
        User doctor = User.builder().email("doctor@example.test").fullName("Doctor").role(Role.DOCTOR).build();
        doctor.setId(8L);
        when(familySecurityUtil.getCurrentUser()).thenReturn(doctor);

        assertThrows(AccessDeniedException.class,
                () -> service.grant(messageConsentRequest("ai-chat-notice.v1"), "doctor-key"));

        verifyNoInteractions(consentRepository, policyService, auditRepository, sessionRepository);
    }

    @Test
    void grant_replayKeyCannotCrossFamilyScope() {
        FamilyRequestContext.set(41L, null);
        AiChatConsentGrantRequest request = messageConsentRequest("ai-chat-notice.v1");
        AtomicReference<AiChatConsent> persisted = new AtomicReference<>();
        when(consentRepository.findByGrantorIdAndRequestKeyHash(eq(7L), anyString()))
                .thenReturn(Optional.empty())
                .thenAnswer(invocation -> Optional.ofNullable(persisted.get()));
        when(consentRepository.saveAndFlush(any(AiChatConsent.class))).thenAnswer(invocation -> {
            AiChatConsent consent = invocation.getArgument(0);
            consent.setId(24L);
            persisted.set(consent);
            return consent;
        });

        service.grant(request, "same-key");
        FamilyRequestContext.set(42L, null);

        assertThrows(DuplicateResourceException.class, () -> service.grant(request, "same-key"));

        ArgumentCaptor<AiChatConsent> captor = ArgumentCaptor.forClass(AiChatConsent.class);
        verify(consentRepository).saveAndFlush(captor.capture());
        assertEquals(41L, captor.getValue().getFamily().getId());
        verifyNoInteractions(policyService, sessionRepository);
    }

    @Test
    void grant_deniesDependentProfileEvenWhenCallerCanReadIt() {
        AiChatConsentGrantRequest request = new AiChatConsentGrantRequest();
        request.setPurpose(AiChatConsentPurpose.AI_CHAT_PROFILE_CONTEXT);
        request.setProfileId(77L);
        request.setDataCategories(Set.of(AiChatDataCategory.BASIC_HEALTH));
        request.setNoticeVersion("ai-chat-notice.v1");
        request.setAcknowledged(true);
        doThrow(new AccessDeniedException("Dependent representation policy is not configured"))
                .when(policyService).authorizeProfileGrant(user, 77L);

        assertThrows(AccessDeniedException.class, () -> service.grant(request, "profile-key"));

        verifyNoInteractions(consentRepository, auditRepository, sessionRepository);
    }

    @Test
    void listReadsOnlyTheCurrentGrantorLedger() {
        AiChatConsent ownConsent = AiChatConsent.builder()
                .purpose(AiChatConsentPurpose.AI_CHAT_MESSAGE_PROCESSING)
                .dataCategories(Set.of())
                .noticeVersion("ai-chat-notice.v1")
                .build();
        ownConsent.setId(51L);
        when(consentRepository.findAllByGrantorIdAndFamilyIdOrderByGrantedAtDescIdDesc(7L, null))
                .thenReturn(List.of(ownConsent));

        var result = service.list(null);

        assertEquals(1, result.size());
        assertEquals(51L, result.get(0).getId());
        verify(consentRepository).findAllByGrantorIdAndFamilyIdOrderByGrantedAtDescIdDesc(7L, null);
    }

    @Test
    void listScopesGrantsToTheValidatedFamilyContext() {
        FamilyRequestContext.set(41L, null);
        when(consentRepository.findAllByGrantorIdAndFamilyIdOrderByGrantedAtDescIdDesc(7L, 41L))
                .thenReturn(List.of());

        assertEquals(List.of(), service.list(null));

        verify(consentRepository).findAllByGrantorIdAndFamilyIdOrderByGrantedAtDescIdDesc(7L, 41L);
    }

    @Test
    void revoke_marksLedgerAndInvalidatesBoundSessionsBeforeReturning() {
        AiChatConsent consent = AiChatConsent.builder()
                .grantor(user)
                .purpose(AiChatConsentPurpose.AI_CHAT_MESSAGE_PROCESSING)
                .dataCategories(Set.of())
                .noticeVersion("ai-chat-notice.v1")
                .build();
        consent.setId(61L);
        when(consentRepository.findByIdAndGrantorIdForUpdate(61L, 7L)).thenReturn(Optional.of(consent));

        service.revoke(61L);

        assertNotNull(consent.getRevokedAt());
        verify(consentRepository).save(consent);
        verify(sessionRepository).revokeSessionsBoundToConsent(61L);
        verify(auditRepository).save(any());
    }

    @Test
    void revokeCannotFindOrChangeAnotherUsersConsent() {
        when(consentRepository.findByIdAndGrantorIdForUpdate(62L, 7L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> service.revoke(62L));

        verify(consentRepository, never()).save(any());
        verifyNoInteractions(auditRepository, sessionRepository);
    }

    @Test
    void agentConsentNeedsProfileAndCategories() {
        AiChatConsentGrantRequest withoutProfile = agentConsentRequest(Set.of(AiChatDataCategory.MEDICATION_LOG));
        withoutProfile.setProfileId(null);

        assertThrows(BadRequestException.class, () -> service.grant(withoutProfile, "agent-1"));
        assertThrows(BadRequestException.class, () -> service.grant(agentConsentRequest(Set.of()), "agent-2"));
        verifyNoInteractions(consentRepository, policyService);
    }

    @Test
    void agentConsentAcceptsDoseLogAndDoctorAvailability() {
        when(policyService.authorizeProfileGrant(user, 77L)).thenReturn(41L);
        when(consentRepository.saveAndFlush(any(AiChatConsent.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        var granted = service.grant(agentConsentRequest(
                Set.of(AiChatDataCategory.MEDICATION_LOG, AiChatDataCategory.DOCTOR_AVAILABILITY)), "agent-3");

        assertEquals(AiChatConsentPurpose.AI_AGENT_ASSIST, granted.consent().getPurpose());
        ArgumentCaptor<AiChatConsent> saved = ArgumentCaptor.forClass(AiChatConsent.class);
        verify(consentRepository).saveAndFlush(saved.capture());
        // The family comes from the authorised profile, not from the message-consent path.
        assertEquals(41L, saved.getValue().getFamily().getId());
        verify(familySecurityUtil).checkCanReadHealthProfile(77L);
    }

    @Test
    void profileContextRejectsAgentOnlyCategories() {
        AiChatConsentGrantRequest request = agentConsentRequest(
                Set.of(AiChatDataCategory.BASIC_HEALTH, AiChatDataCategory.MEDICATION_LOG));
        request.setPurpose(AiChatConsentPurpose.AI_CHAT_PROFILE_CONTEXT);

        assertThrows(BadRequestException.class, () -> service.grant(request, "profile-agent"));
        verifyNoInteractions(consentRepository, policyService);
    }

    private AiChatConsentGrantRequest agentConsentRequest(Set<AiChatDataCategory> categories) {
        AiChatConsentGrantRequest request = new AiChatConsentGrantRequest();
        request.setPurpose(AiChatConsentPurpose.AI_AGENT_ASSIST);
        request.setProfileId(77L);
        request.setDataCategories(categories);
        request.setNoticeVersion("ai-chat-notice.v1");
        request.setAcknowledged(true);
        return request;
    }

    private AiChatConsentGrantRequest messageConsentRequest(String noticeVersion) {
        AiChatConsentGrantRequest request = new AiChatConsentGrantRequest();
        request.setPurpose(AiChatConsentPurpose.AI_CHAT_MESSAGE_PROCESSING);
        request.setDataCategories(Set.of());
        request.setNoticeVersion(noticeVersion);
        request.setAcknowledged(true);
        return request;
    }
}
