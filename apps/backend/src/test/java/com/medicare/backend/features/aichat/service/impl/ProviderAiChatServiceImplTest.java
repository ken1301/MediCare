package com.medicare.backend.features.aichat.service.impl;

import com.medicare.backend.features.aichat.service.AiChatEmergencyGuard;
import java.util.List;
import com.medicare.backend.features.aichat.dto.response.ChatV2SafetyResponse;
import com.medicare.backend.features.aichat.dto.response.ChatV2StructuredResponse;
import com.medicare.backend.features.aichat.service.ValidatedChatV2Output;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.core.exception.UpstreamServiceException;
import com.medicare.backend.features.ai.AiGatewayClient;
import com.medicare.backend.features.aichat.dto.request.ChatRequest;
import com.medicare.backend.features.aichat.dto.response.ChatV2Response;
import com.medicare.backend.features.aichat.entity.AiChatConsent;
import com.medicare.backend.features.aichat.entity.AiChatSession;
import com.medicare.backend.features.aichat.enums.AiChatConsentPurpose;
import com.medicare.backend.features.aichat.enums.ChatMode;
import com.medicare.backend.features.aichat.exception.AiChatContextMismatchException;
import com.medicare.backend.features.aichat.repository.AiChatMessageRepository;
import com.medicare.backend.features.aichat.repository.AiChatSessionRepository;
import com.medicare.backend.features.aichat.service.AiChatAuthorization;
import com.medicare.backend.features.aichat.service.AiChatPolicyService;
import com.medicare.backend.features.aichat.service.AiChatSendClaim;
import com.medicare.backend.features.aichat.service.AiChatSendPersistenceService;
import com.medicare.backend.features.aichat.service.AiChatV2OutputValidator;
import com.medicare.backend.features.aichat.service.ProfileContextBuilder;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.family.util.FamilySecurityUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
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
    @Mock
    private ProfileContextBuilder profileContextBuilder;
    @Mock
    private AiChatSendPersistenceService sendPersistenceService;
    @Mock
    private AiChatV2OutputValidator outputValidator;
    @Mock
    private AiGatewayClient aiGatewayClient;
    @Spy
    private ObjectMapper objectMapper = new ObjectMapper();
    @Spy
    private AiChatEmergencyGuard emergencyGuard = new AiChatEmergencyGuard();
    @Spy
    private com.medicare.backend.features.aichat.service.AiChatInputSanitizer inputSanitizer =
            new com.medicare.backend.features.aichat.service.AiChatInputSanitizer();
    @Spy
    private com.medicare.backend.features.aichat.service.KnowledgeRetriever knowledgeRetriever =
            new com.medicare.backend.features.aichat.service.KnowledgeRetriever(
                    new com.medicare.backend.features.aichat.service.AiChatKnowledgeBase(new ObjectMapper()));
    @Spy
    private com.medicare.backend.features.aichat.service.AiChatOutputSafetyFilter outputSafetyFilter =
            new com.medicare.backend.features.aichat.service.AiChatOutputSafetyFilter();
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
    void sendMessage_doesNotReachGatewayWhenClaimFails() {
        ChatRequest request = request(ChatMode.GENERAL, null);
        when(familySecurityUtil.getCurrentUser()).thenReturn(user);
        when(policyService.authorizeRequest(user, ChatMode.GENERAL, null)).thenReturn(
                new AiChatAuthorization(ChatMode.GENERAL, null, null, activeMessageConsent(), null));
        when(sendPersistenceService.claimAndOpen(eq(user), eq(request), any(), any(), any()))
                .thenThrow(new UpstreamServiceException("Claim failed"));

        assertThrows(UpstreamServiceException.class, () -> service.sendMessage(request, "new-key"));

        verify(policyService).authorizeRequest(user, ChatMode.GENERAL, null);
        verifyNoInteractions(sessionRepository, messageRepository, aiGatewayClient);
    }

    @Test
    void completedRetryReauthorizesSessionBeforeReturningCachedResponse() {
        ChatRequest request = request(ChatMode.GENERAL, null);
        AiChatAuthorization authorization = new AiChatAuthorization(
                ChatMode.GENERAL, null, null, activeMessageConsent(), null);
        AiChatSession session = AiChatSession.builder().user(user).status("REVOKED").mode("GENERAL").build();
        session.setId(82L);
        when(familySecurityUtil.getCurrentUser()).thenReturn(user);
        when(policyService.authorizeRequest(user, ChatMode.GENERAL, null)).thenReturn(authorization);
        when(sendPersistenceService.claimAndOpen(eq(user), eq(request), eq(authorization), any(), any()))
                .thenReturn(new AiChatSendClaim(82L, null, true,
                        ChatV2Response.builder().conversationId(82L).build()));
        when(sessionRepository.findByIdAndUserId(82L, 10L)).thenReturn(Optional.of(session));
        doThrow(new AiChatContextMismatchException()).when(policyService).authorizeSession(user, session);

        assertThrows(AiChatContextMismatchException.class,
                () -> service.sendMessage(request, "cached-key"));

        verifyNoInteractions(aiGatewayClient, messageRepository);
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

        assertThrows(AiChatContextMismatchException.class, () -> service.sendMessage(request, "scope-key"));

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

    @Test
    void emergencyQuestionStillWarnsWhenTheAiServiceFails() {
        ChatRequest request = request(ChatMode.GENERAL, null);
        request.setMessage("Bé nhà tôi đang co giật và môi tím tái");
        stubGeneralSendUpToGateway(request);
        when(aiGatewayClient.chatV2(any())).thenThrow(new UpstreamServiceException("AI down"));

        ChatV2Response response = service.sendMessage(request, "emergency-key");

        assertEquals(AiChatEmergencyGuard.EMERGENCY_REPLY, response.getReply());
        assertEquals("emergency", response.getStructured().riskLevel());
        assertEquals(true, response.getStructured().safety().needsEmergency());
        assertEquals(List.of("go_emergency", "book_doctor"), response.getStructured().recommendedActions());
    }

    @Test
    void emergencyQuestionOverridesACalmModelAnswer() {
        ChatRequest request = request(ChatMode.GENERAL, null);
        request.setMessage("Tôi bị đau ngực dữ dội, khó thở từ sáng");
        stubGeneralSendUpToGateway(request);
        when(aiGatewayClient.chatV2(any())).thenReturn(null);
        when(outputValidator.validate(any(), eq(ChatMode.GENERAL), any(), any())).thenReturn(calmOutput());

        ChatV2Response response = service.sendMessage(request, "calm-key");

        assertEquals("Có thể nghỉ ngơi và theo dõi.", response.getReply());
        assertEquals("emergency", response.getStructured().riskLevel());
        assertEquals(true, response.getStructured().safety().needsEmergency());
        assertEquals(true, response.getStructured().safety().needsDoctor());
        assertEquals(List.of("go_emergency", "book_doctor", "track_symptom"),
                response.getStructured().recommendedActions());
    }

    @Test
    void nonEmergencyFailureIsStillReportedAsAnError() {
        ChatRequest request = request(ChatMode.GENERAL, null);
        request.setMessage("Uống nhiều nước có tốt không?");
        stubGeneralSendUpToGateway(request);
        when(aiGatewayClient.chatV2(any())).thenThrow(new UpstreamServiceException("AI down"));

        assertThrows(UpstreamServiceException.class, () -> service.sendMessage(request, "plain-key"));
        verify(sendPersistenceService, never()).persistCompletedSend(
                any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void sendsAndStoresTheRedactedMessage() {
        ChatRequest request = request(ChatMode.GENERAL, null);
        request.setMessage("Gọi 0912345678, bé bị ho");
        stubGeneralSendUpToGateway(request);
        when(aiGatewayClient.chatV2(any())).thenReturn(null);
        when(outputValidator.validate(any(), eq(ChatMode.GENERAL), any(), any())).thenReturn(calmOutput());

        ChatV2Response response = service.sendMessage(request, "redact-key");

        org.mockito.ArgumentCaptor<com.medicare.backend.features.aichat.dto.request.ChatV2GatewayRequest> sent =
                org.mockito.ArgumentCaptor.forClass(
                        com.medicare.backend.features.aichat.dto.request.ChatV2GatewayRequest.class);
        verify(aiGatewayClient).chatV2(sent.capture());
        assertEquals("Gọi [số điện thoại], bé bị ho", sent.getValue().message());
        verify(sendPersistenceService).persistCompletedSend(
                eq(user), eq(81L), eq(0L), any(), any(), eq("Gọi [số điện thoại], bé bị ho"), any());
        assertEquals(Boolean.TRUE, response.getStructured().safety().inputRedacted());
    }

    @Test
    void cleanMessageHasNoRedactedFlag() {
        ChatRequest request = request(ChatMode.GENERAL, null);
        request.setMessage("Bé sốt 38,5 độ");
        stubGeneralSendUpToGateway(request);
        when(aiGatewayClient.chatV2(any())).thenReturn(null);
        when(outputValidator.validate(any(), eq(ChatMode.GENERAL), any(), any())).thenReturn(calmOutput());

        ChatV2Response response = service.sendMessage(request, "clean-key");

        assertEquals(null, response.getStructured().safety().inputRedacted());
    }

    @Test
    void dangerousReplyIsFilteredBeforeEmergencyGuard() {
        ChatRequest request = request(ChatMode.GENERAL, null);
        request.setMessage("Bé bị ho, uống thuốc gì?");
        stubGeneralSendUpToGateway(request);
        when(aiGatewayClient.chatV2(any())).thenReturn(null);
        when(outputValidator.validate(any(), eq(ChatMode.GENERAL), any(), any())).thenReturn(outputWithReply("Uống 500mg ngay."));

        ChatV2Response response = service.sendMessage(request, "filter-key");

        assertEquals(com.medicare.backend.features.aichat.service.AiChatOutputSafetyFilter.DOSE_REPLACEMENT,
                response.getReply());
        assertEquals(Boolean.TRUE, response.getStructured().safety().outputFiltered());
        assertEquals(true, response.getStructured().safety().needsDoctor());
    }

    @Test
    void filteredEmergencyAnswerStillOffersEmergencyActions() {
        ChatRequest request = request(ChatMode.GENERAL, null);
        request.setMessage("Bé đang co giật, cho uống gì?");
        stubGeneralSendUpToGateway(request);
        when(aiGatewayClient.chatV2(any())).thenReturn(null);
        when(outputValidator.validate(any(), eq(ChatMode.GENERAL), any(), any())).thenReturn(outputWithReply("Uống 2 viên hạ sốt."));

        ChatV2Response response = service.sendMessage(request, "filter-emergency-key");

        assertEquals(true, response.getStructured().safety().needsEmergency());
        assertEquals(Boolean.TRUE, response.getStructured().safety().outputFiltered());
        assertEquals("go_emergency", response.getStructured().recommendedActions().get(0));
    }

    @Test
    void sendsMatchingKnowledgeAndValidatesAgainstIt() {
        ChatRequest request = request(ChatMode.GENERAL, null);
        request.setMessage("Bé nhà tôi bị sốt");
        stubGeneralSendUpToGateway(request);
        when(aiGatewayClient.chatV2(any())).thenReturn(null);
        when(outputValidator.validate(any(), eq(ChatMode.GENERAL), any(), any())).thenReturn(calmOutput());

        service.sendMessage(request, "knowledge-key");

        org.mockito.ArgumentCaptor<com.medicare.backend.features.aichat.dto.request.ChatV2GatewayRequest> sent =
                org.mockito.ArgumentCaptor.forClass(
                        com.medicare.backend.features.aichat.dto.request.ChatV2GatewayRequest.class);
        verify(aiGatewayClient).chatV2(sent.capture());
        assertEquals("kb:fever-child", sent.getValue().knowledgeSnippets().get(0).ref());
        org.mockito.ArgumentCaptor<List<com.medicare.backend.features.aichat.service.KnowledgeEntry>> used =
                org.mockito.ArgumentCaptor.forClass(List.class);
        verify(outputValidator).validate(any(), eq(ChatMode.GENERAL), any(), used.capture());
        assertEquals(sent.getValue().knowledgeSnippets().size(), used.getValue().size());
    }

    @Test
    void followUpGetsKnowledgeFromTheLastUserTurn() {
        ChatRequest request = request(ChatMode.GENERAL, null);
        request.setMessage("Còn người lớn thì sao?");
        stubGeneralSendUpToGateway(request);
        List<com.medicare.backend.features.aichat.entity.AiChatMessage> newestFirst = new java.util.ArrayList<>();
        newestFirst.add(message("ASSISTANT", "Cho trẻ uống oresol từng ngụm nhỏ."));
        newestFirst.add(message("USER", "Trẻ bị tiêu chảy thì bù nước thế nào?"));
        when(messageRepository.findTop12BySessionIdOrderByCreatedAtDescIdDesc(81L)).thenReturn(newestFirst);
        when(aiGatewayClient.chatV2(any())).thenReturn(null);
        when(outputValidator.validate(any(), eq(ChatMode.GENERAL), any(), any())).thenReturn(calmOutput());

        service.sendMessage(request, "follow-up-key");

        org.mockito.ArgumentCaptor<com.medicare.backend.features.aichat.dto.request.ChatV2GatewayRequest> sent =
                org.mockito.ArgumentCaptor.forClass(
                        com.medicare.backend.features.aichat.dto.request.ChatV2GatewayRequest.class);
        verify(aiGatewayClient).chatV2(sent.capture());
        assertTrue(sent.getValue().knowledgeSnippets().stream()
                .anyMatch(snippet -> snippet.ref().equals("kb:diarrhoea-rehydration")));
    }

    @Test
    void sendsLastSixTurnsOldestFirstAndTrimmed() {
        ChatRequest request = request(ChatMode.GENERAL, null);
        request.setMessage("Còn bé dưới 3 tháng thì sao?");
        stubGeneralSendUpToGateway(request);
        List<com.medicare.backend.features.aichat.entity.AiChatMessage> newestFirst = new java.util.ArrayList<>();
        for (int turn = 6; turn >= 1; turn--) {
            newestFirst.add(message("ASSISTANT", "Trả lời " + turn));
            newestFirst.add(message("USER", turn == 1 ? "x".repeat(1500) : "Hỏi " + turn));
        }
        when(messageRepository.findTop12BySessionIdOrderByCreatedAtDescIdDesc(81L)).thenReturn(newestFirst);
        when(aiGatewayClient.chatV2(any())).thenReturn(null);
        when(outputValidator.validate(any(), eq(ChatMode.GENERAL), any(), any())).thenReturn(calmOutput());

        service.sendMessage(request, "history-key");

        org.mockito.ArgumentCaptor<com.medicare.backend.features.aichat.dto.request.ChatV2GatewayRequest> sent =
                org.mockito.ArgumentCaptor.forClass(
                        com.medicare.backend.features.aichat.dto.request.ChatV2GatewayRequest.class);
        verify(aiGatewayClient).chatV2(sent.capture());
        var history = sent.getValue().history();
        assertEquals(12, history.size());
        assertEquals("user", history.get(0).role());
        assertEquals(1000, history.get(0).content().length());
        assertEquals("assistant", history.get(1).role());
        assertEquals("Trả lời 1", history.get(1).content());
        assertEquals("Trả lời 6", history.get(11).content());
    }

    @Test
    void historyComesOnlyFromTheSessionOfThisSend() {
        ChatRequest request = request(ChatMode.GENERAL, null);
        request.setMessage("Bé sốt nhẹ");
        stubGeneralSendUpToGateway(request);
        when(aiGatewayClient.chatV2(any())).thenReturn(null);
        when(outputValidator.validate(any(), eq(ChatMode.GENERAL), any(), any())).thenReturn(calmOutput());

        service.sendMessage(request, "fresh-key");

        // The claim opened session 81; no other session (for example an earlier PROFILE one) is read.
        verify(messageRepository).findTop12BySessionIdOrderByCreatedAtDescIdDesc(81L);
        verify(messageRepository, org.mockito.Mockito.times(1))
                .findTop12BySessionIdOrderByCreatedAtDescIdDesc(any());
        org.mockito.ArgumentCaptor<com.medicare.backend.features.aichat.dto.request.ChatV2GatewayRequest> sent =
                org.mockito.ArgumentCaptor.forClass(
                        com.medicare.backend.features.aichat.dto.request.ChatV2GatewayRequest.class);
        verify(aiGatewayClient).chatV2(sent.capture());
        assertEquals(List.of(), sent.getValue().history());
    }

    private static com.medicare.backend.features.aichat.entity.AiChatMessage message(String role, String content) {
        return com.medicare.backend.features.aichat.entity.AiChatMessage.builder().role(role).content(content).build();
    }

    private ValidatedChatV2Output outputWithReply(String reply) {
        ValidatedChatV2Output calm = calmOutput();
        return new ValidatedChatV2Output(reply, calm.structured(), calm.sources());
    }

    private void stubGeneralSendUpToGateway(ChatRequest request) {
        AiChatAuthorization authorization = new AiChatAuthorization(
                ChatMode.GENERAL, null, null, activeMessageConsent(), null);
        AiChatSession session = AiChatSession.builder().user(user).status("ACTIVE").mode("GENERAL").build();
        session.setId(81L);
        when(familySecurityUtil.getCurrentUser()).thenReturn(user);
        when(policyService.authorizeRequest(user, ChatMode.GENERAL, null)).thenReturn(authorization);
        when(policyService.authorizeSession(user, session)).thenReturn(authorization);
        when(sendPersistenceService.claimAndOpen(eq(user), eq(request), eq(authorization), any(), any()))
                .thenReturn(new AiChatSendClaim(81L, 0L, false, null));
        when(sessionRepository.findByIdAndUserId(81L, 10L)).thenReturn(Optional.of(session));
        org.mockito.Mockito.lenient().when(sendPersistenceService.persistCompletedSend(
                        eq(user), eq(81L), eq(0L), any(), any(), any(), any()))
                .thenAnswer(invocation -> {
                    ChatV2Response response = invocation.getArgument(6);
                    response.setMessageId(9L);
                    return response;
                });
    }

    private ValidatedChatV2Output calmOutput() {
        return new ValidatedChatV2Output(
                "Có thể nghỉ ngơi và theo dõi.",
                new ChatV2StructuredResponse("chat.v2", "symptom_triage", "Theo dõi thêm.", List.of(),
                        "low", List.of(), List.of("track_symptom"),
                        new ChatV2SafetyResponse(false, false, "AI không thay thế bác sĩ."), List.of()),
                List.of());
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
