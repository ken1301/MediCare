package com.medicare.backend.features.aichat.service.impl;

import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.core.exception.UpstreamServiceException;
import com.medicare.backend.features.aichat.dto.request.ChatRequest;
import com.medicare.backend.features.aichat.entity.AiChatConsent;
import com.medicare.backend.features.aichat.entity.AiChatSession;
import com.medicare.backend.features.aichat.enums.AiChatConsentPurpose;
import com.medicare.backend.features.aichat.enums.ChatMode;
import com.medicare.backend.features.aichat.exception.AiChatContextMismatchException;
import com.medicare.backend.features.aichat.repository.AiChatMessageRepository;
import com.medicare.backend.features.aichat.repository.AiChatSessionRepository;
import com.medicare.backend.features.aichat.service.AiChatAuthorization;
import com.medicare.backend.features.aichat.service.AiChatPolicyService;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.family.util.FamilySecurityUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProviderAiChatServiceImplTest {

    @Mock
    private FamilySecurityUtil familySecurityUtil;
    @Mock
    private AiChatSessionRepository sessionRepository;
    @Mock
    private AiChatMessageRepository messageRepository;
    @Mock
    private AiChatPolicyService policyService;
    @InjectMocks
    private ProviderAiChatServiceImpl service;

    private User user;

    @BeforeEach
    void setUp() {
        user = User.builder()
                .email("patient@example.test")
                .fullName("Patient")
                .role(Role.USER)
                .build();
        user.setId(10L);
    }

    @Test
    void sendMessage_missingV2ModeCannotBeAuthorizedByLegacyConsentField() {
        ChatRequest legacyShape = new ChatRequest();
        legacyShape.setMessage("Hello");

        assertThrows(BadRequestException.class, () -> service.sendMessage(legacyShape, "legacy-key"));

        verifyNoInteractions(familySecurityUtil, policyService, sessionRepository, messageRepository);
    }

    @Test
    void sendMessage_rechecksAuthorizationBeforeAnyCachedOrProviderResponseCanBeUsed() {
        ChatRequest request = request(ChatMode.GENERAL, null);
        when(familySecurityUtil.getCurrentUser()).thenReturn(user);
        doThrow(new AccessDeniedException("Consent missing or revoked"))
                .when(policyService).authorizeRequest(user, ChatMode.GENERAL, null);

        assertThrows(AccessDeniedException.class, () -> service.sendMessage(request, "replay-key"));

        verify(policyService).authorizeRequest(user, ChatMode.GENERAL, null);
        verifyNoInteractions(sessionRepository, messageRepository);
    }

    @Test
    void sendMessage_authorizedRequestFailsClosedBeforeLegacyPythonGatewayOrPersistence() {
        ChatRequest request = request(ChatMode.GENERAL, null);
        when(familySecurityUtil.getCurrentUser()).thenReturn(user);
        when(policyService.authorizeRequest(user, ChatMode.GENERAL, null)).thenReturn(
                new AiChatAuthorization(ChatMode.GENERAL, null, null, activeMessageConsent(), null));

        assertThrows(UpstreamServiceException.class, () -> service.sendMessage(request, "new-key"));

        verify(policyService).authorizeRequest(user, ChatMode.GENERAL, null);
        verifyNoInteractions(sessionRepository, messageRepository);
    }

    @Test
    void sendMessage_cannotReuseSessionAcrossModeOrProfileScope() {
        ChatRequest request = request(ChatMode.PROFILE, 55L);
        request.setConversationId(81L);
        AiChatSession legacyGeneral = AiChatSession.builder()
                .user(user)
                .status("ACTIVE")
                .mode("GENERAL")
                .build();
        legacyGeneral.setId(81L);
        when(familySecurityUtil.getCurrentUser()).thenReturn(user);
        when(policyService.authorizeRequest(user, ChatMode.PROFILE, 55L)).thenReturn(
                new AiChatAuthorization(ChatMode.PROFILE, null, null, activeMessageConsent(), new AiChatConsent()));
        when(sessionRepository.findByIdAndUserId(81L, 10L)).thenReturn(Optional.of(legacyGeneral));
        when(policyService.authorizeSession(user, legacyGeneral)).thenReturn(
                new AiChatAuthorization(ChatMode.GENERAL, null, null, activeMessageConsent(), null));

        assertThrows(AiChatContextMismatchException.class, () -> service.sendMessage(request));

        verify(sessionRepository).findByIdAndUserId(81L, 10L);
        verify(messageRepository, never()).save(any());
    }

    @Test
    void getSessionMessages_reauthorizesLegacyOrRevokedSessionBeforeReadingHistory() {
        AiChatSession legacy = AiChatSession.builder()
                .user(user)
                .status("LEGACY")
                .mode("LEGACY")
                .build();
        legacy.setId(91L);
        when(familySecurityUtil.getCurrentUser()).thenReturn(user);
        when(sessionRepository.findByIdAndUserId(91L, 10L)).thenReturn(Optional.of(legacy));
        doThrow(new AiChatContextMismatchException()).when(policyService).authorizeSession(user, legacy);

        assertThrows(AiChatContextMismatchException.class,
                () -> service.getSessionMessages(91L, org.springframework.data.domain.PageRequest.of(0, 20)));

        verify(policyService).authorizeSession(user, legacy);
        verifyNoInteractions(messageRepository);
    }

    @Test
    void sendMessage_rejectsInvalidIdempotencyKeyBeforeAuthentication() {
        ChatRequest request = request(ChatMode.GENERAL, null);

        assertThrows(BadRequestException.class, () -> service.sendMessage(request, " "));
        assertThrows(BadRequestException.class, () -> service.sendMessage(request, "k".repeat(129)));

        verifyNoInteractions(familySecurityUtil, policyService, sessionRepository, messageRepository);
    }

    private ChatRequest request(ChatMode mode, Long profileId) {
        ChatRequest request = new ChatRequest();
        request.setMessage("Can you help?");
        request.setMode(mode);
        request.setProfileId(profileId);
        return request;
    }

    private AiChatConsent activeMessageConsent() {
        AiChatConsent consent = new AiChatConsent();
        consent.setId(100L);
        consent.setPurpose(AiChatConsentPurpose.AI_CHAT_MESSAGE_PROCESSING);
        consent.setNoticeVersion("ai-chat-notice.v1");
        return consent;
    }
}
