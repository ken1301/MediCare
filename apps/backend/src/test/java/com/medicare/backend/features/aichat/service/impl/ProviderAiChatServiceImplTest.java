package com.medicare.backend.features.aichat.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.core.exception.DuplicateResourceException;
import com.medicare.backend.core.exception.RateLimitExceededException;
import com.medicare.backend.core.exception.ResourceNotFoundException;
import com.medicare.backend.core.exception.UpstreamServiceException;
import com.medicare.backend.features.ai.AiGatewayClient;
import com.medicare.backend.features.ai.AiQuotaService;
import com.medicare.backend.features.aichat.dto.request.ChatRequest;
import com.medicare.backend.features.aichat.dto.response.ChatResponse;
import com.medicare.backend.features.aichat.entity.AiChatIdempotencyRecord;
import com.medicare.backend.features.aichat.entity.AiChatMessage;
import com.medicare.backend.features.aichat.entity.AiChatSession;
import com.medicare.backend.features.aichat.repository.AiChatIdempotencyRecordRepository;
import com.medicare.backend.features.aichat.repository.AiChatMessageRepository;
import com.medicare.backend.features.aichat.repository.AiChatSessionRepository;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.family.util.FamilySecurityUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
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
    private AiGatewayClient aiGatewayClient;

    @Mock
    private AiQuotaService aiQuotaService;

    @Mock
    private AiChatIdempotencyRecordRepository idempotencyRecordRepository;

    private ObjectMapper objectMapper;

    private ProviderAiChatServiceImpl service;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        service = new ProviderAiChatServiceImpl(
                familySecurityUtil,
                sessionRepository,
                messageRepository,
                aiGatewayClient,
                aiQuotaService,
                idempotencyRecordRepository,
                objectMapper
        );
    }

    @Test
    void sendMessage_createsSessionPersistsMessagesAndCallsAiGateway() {
        User user = User.builder()
                .email("patient@example.test")
                .passwordHash("hash")
                .fullName("Patient")
                .role(Role.USER)
                .build();
        user.setId(10L);
        AiChatSession savedSession = AiChatSession.builder()
                .user(user)
                .title("Con toi bi sot")
                .status("ACTIVE")
                .build();
        savedSession.setId(77L);
        ChatRequest request = new ChatRequest();
        request.setMessage("Con toi bi sot nen lam gi?");
        request.setConsentGiven(true);

        when(familySecurityUtil.getCurrentUser()).thenReturn(user);
        when(sessionRepository.findByUserIdAndStatus(10L, "ACTIVE")).thenReturn(Optional.empty());
        when(sessionRepository.save(any(AiChatSession.class))).thenReturn(savedSession);
        when(aiGatewayClient.chat(request.getMessage(), 77L)).thenReturn(ChatResponse.builder()
                .reply("Theo doi nhiet do va hoi bac si neu sot cao.")
                .conversationId(77L)
                .build());

        ChatResponse response = service.sendMessage(request);

        assertEquals("Theo doi nhiet do va hoi bac si neu sot cao.", response.getReply());
        assertEquals(77L, response.getConversationId());

        InOrder inOrder = inOrder(familySecurityUtil, aiQuotaService, sessionRepository, messageRepository, aiGatewayClient);
        inOrder.verify(familySecurityUtil).getCurrentUser();
        inOrder.verify(aiQuotaService).checkQuota(10L, "chat");
        inOrder.verify(sessionRepository).findByUserIdAndStatus(10L, "ACTIVE");
        inOrder.verify(sessionRepository).save(any(AiChatSession.class));
        inOrder.verify(messageRepository).save(any(AiChatMessage.class));
        inOrder.verify(aiGatewayClient).chat(request.getMessage(), 77L);

        ArgumentCaptor<AiChatMessage> messageCaptor = ArgumentCaptor.forClass(AiChatMessage.class);
        verify(messageRepository, times(2)).save(messageCaptor.capture());
        assertEquals("USER", messageCaptor.getAllValues().get(0).getRole());
        assertEquals("ASSISTANT", messageCaptor.getAllValues().get(1).getRole());
    }

    @Test
    void getSessionMessages_rejectsInvalidSessionIdBeforeRepositoryAccess() {
        assertThrows(BadRequestException.class,
                () -> service.getSessionMessages(0L, PageRequest.of(0, 10)));
        assertThrows(BadRequestException.class,
                () -> service.getSessionMessages(null, PageRequest.of(0, 10)));

        verifyNoInteractions(
                familySecurityUtil,
                sessionRepository,
                messageRepository,
                aiGatewayClient,
                aiQuotaService,
                idempotencyRecordRepository
        );
    }

    @Test
    void sendMessage_usesRequestedOwnedActiveSession() {
        User user = User.builder()
                .email("patient@example.test")
                .passwordHash("hash")
                .fullName("Patient")
                .role(Role.USER)
                .build();
        user.setId(10L);
        AiChatSession requestedSession = AiChatSession.builder()
                .user(user)
                .title("Requested conversation")
                .status("ACTIVE")
                .build();
        requestedSession.setId(88L);

        ChatRequest request = new ChatRequest();
        request.setMessage("Continue this conversation");
        request.setConversationId(88L);
        request.setConsentGiven(true);

        when(familySecurityUtil.getCurrentUser()).thenReturn(user);
        when(sessionRepository.findByIdAndUserId(88L, 10L)).thenReturn(Optional.of(requestedSession));
        when(aiGatewayClient.chat(request.getMessage(), 88L)).thenReturn(ChatResponse.builder()
                .reply("Continued reply")
                .build());

        ChatResponse response = service.sendMessage(request);

        assertEquals(88L, response.getConversationId());
        verify(sessionRepository).findByIdAndUserId(88L, 10L);
        verify(sessionRepository, never()).findByUserIdAndStatus(10L, "ACTIVE");
        verify(sessionRepository, never()).save(any(AiChatSession.class));
        verify(aiGatewayClient).chat(request.getMessage(), 88L);
    }

    @Test
    void sendMessage_rejectsInactiveRequestedSessionBeforeQuota() {
        User user = User.builder()
                .email("patient@example.test")
                .passwordHash("hash")
                .fullName("Patient")
                .role(Role.USER)
                .build();
        user.setId(10L);
        AiChatSession inactiveSession = AiChatSession.builder()
                .user(user)
                .title("Closed conversation")
                .status("CLOSED")
                .build();
        inactiveSession.setId(98L);

        ChatRequest request = new ChatRequest();
        request.setMessage("Message");
        request.setConversationId(98L);
        request.setConsentGiven(true);

        when(familySecurityUtil.getCurrentUser()).thenReturn(user);
        when(sessionRepository.findByIdAndUserId(98L, 10L)).thenReturn(Optional.of(inactiveSession));

        assertThrows(BadRequestException.class, () -> service.sendMessage(request));

        verify(aiQuotaService, never()).checkQuota(any(), any());
        verifyNoInteractions(messageRepository, aiGatewayClient);
    }
    @Test
    void sendMessage_rejectsRequestedSessionOwnedByAnotherUser() {
        User user = User.builder()
                .email("patient@example.test")
                .passwordHash("hash")
                .fullName("Patient")
                .role(Role.USER)
                .build();
        user.setId(10L);

        ChatRequest request = new ChatRequest();
        request.setMessage("Message");
        request.setConversationId(99L);
        request.setConsentGiven(true);

        when(familySecurityUtil.getCurrentUser()).thenReturn(user);
        when(sessionRepository.findByIdAndUserId(99L, 10L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> service.sendMessage(request));

        verify(aiQuotaService, never()).checkQuota(any(), any());
        verifyNoInteractions(messageRepository, aiGatewayClient);
        verify(sessionRepository, never()).findByUserIdAndStatus(any(), any());
        verify(sessionRepository, never()).save(any(AiChatSession.class));
    }
    @Test
    void sendMessage_enforcesQuotaBeforeSessionCreationOrMessageSaving_onExceeded() {
        User user = User.builder()
                .email("patient@example.test")
                .passwordHash("hash")
                .fullName("Patient")
                .role(Role.USER)
                .build();
        user.setId(10L);
        ChatRequest request = new ChatRequest();
        request.setMessage("Message");
        request.setConsentGiven(true);

        when(familySecurityUtil.getCurrentUser()).thenReturn(user);
        doThrow(new RateLimitExceededException("Rate limit exceeded"))
                .when(aiQuotaService).checkQuota(10L, "chat");

        assertThrows(RateLimitExceededException.class, () -> service.sendMessage(request));

        verify(aiQuotaService).checkQuota(10L, "chat");
        verifyNoInteractions(sessionRepository);
        verifyNoInteractions(messageRepository);
        verifyNoInteractions(aiGatewayClient);
    }

    @Test
    void sendMessage_redisError_failsClosedWithoutChatSideEffects() {
        User user = User.builder()
                .email("patient@example.test")
                .passwordHash("hash")
                .fullName("Patient")
                .role(Role.USER)
                .build();
        user.setId(10L);
        ChatRequest request = new ChatRequest();
        request.setMessage("Message");
        request.setConsentGiven(true);

        when(familySecurityUtil.getCurrentUser()).thenReturn(user);
        doThrow(new UpstreamServiceException("Không thể xác thực giới hạn sử dụng AI. Vui lòng thử lại sau."))
                .when(aiQuotaService).checkQuota(10L, "chat");

        assertThrows(UpstreamServiceException.class, () -> service.sendMessage(request));

        verify(aiQuotaService).checkQuota(10L, "chat");
        verifyNoInteractions(sessionRepository);
        verifyNoInteractions(messageRepository);
        verifyNoInteractions(aiGatewayClient);
    }

    @Test
    void sendMessage_keyedFirstRequestAndCompletedReplay_verifiesQuotaAndGatewayOnceAndMessageSaveTwiceTotal() throws Exception {
        User user = User.builder()
                .email("patient@example.test")
                .passwordHash("hash")
                .fullName("Patient")
                .role(Role.USER)
                .build();
        user.setId(10L);

        ChatRequest request = new ChatRequest();
        request.setMessage("Test message");
        request.setConsentGiven(true);

        AiChatSession savedSession = AiChatSession.builder()
                .user(user)
                .title("Test message")
                .status("ACTIVE")
                .build();
        savedSession.setId(88L);

        ChatResponse initialChatResponse = ChatResponse.builder()
                .reply("AI reply text")
                .conversationId(88L)
                .build();

        String rawKey = "idempotency-key-123";
        String keyHash = sha256(rawKey);

        when(familySecurityUtil.getCurrentUser()).thenReturn(user);

        // First request: no existing record
        when(idempotencyRecordRepository.findByUserIdAndKeyHash(10L, keyHash)).thenReturn(Optional.empty());

        ArgumentCaptor<AiChatIdempotencyRecord> claimCaptor = ArgumentCaptor.forClass(AiChatIdempotencyRecord.class);
        when(idempotencyRecordRepository.saveAndFlush(claimCaptor.capture())).thenAnswer(invocation -> invocation.getArgument(0));

        when(sessionRepository.findByUserIdAndStatus(10L, "ACTIVE")).thenReturn(Optional.empty());
        when(sessionRepository.save(any(AiChatSession.class))).thenReturn(savedSession);
        when(aiGatewayClient.chat(request.getMessage(), 88L)).thenReturn(initialChatResponse);

        // Execute first call
        ChatResponse firstResponse = service.sendMessage(request, rawKey);

        assertEquals("AI reply text", firstResponse.getReply());
        assertEquals(88L, firstResponse.getConversationId());

        AiChatIdempotencyRecord capturedClaim = claimCaptor.getValue();
        assertEquals(keyHash, capturedClaim.getKeyHash());
        org.junit.jupiter.api.Assertions.assertNotNull(capturedClaim.getRequestHash());

        // Setup replay: findByUserIdAndKeyHash returns COMPLETED record with captured requestHash
        AiChatIdempotencyRecord completedRecord = AiChatIdempotencyRecord.builder()
                .user(user)
                .keyHash(keyHash)
                .requestHash(capturedClaim.getRequestHash())
                .status("COMPLETED")
                .responseJson(objectMapper.writeValueAsString(initialChatResponse))
                .conversationId(88L)
                .expiresAt(Instant.now().plus(Duration.ofHours(24)))
                .build();

        when(idempotencyRecordRepository.findByUserIdAndKeyHash(10L, keyHash)).thenReturn(Optional.of(completedRecord));

        // Execute second call (replay)
        ChatResponse secondResponse = service.sendMessage(request, rawKey);

        assertEquals("AI reply text", secondResponse.getReply());
        assertEquals(88L, secondResponse.getConversationId());

        // Verifications across both calls:
        // Quota checked exactly once
        verify(aiQuotaService, times(1)).checkQuota(10L, "chat");
        // Gateway chat called exactly once
        verify(aiGatewayClient, times(1)).chat(request.getMessage(), 88L);
        // Message saved exactly twice total (USER message and ASSISTANT message from call 1)
        verify(messageRepository, times(2)).save(any(AiChatMessage.class));
    }

    @Test
    void sendMessage_keyedMismatchedPayload_throwsBadRequestWithNoSideEffects() throws Exception {
        User user = User.builder()
                .email("patient@example.test")
                .passwordHash("hash")
                .fullName("Patient")
                .role(Role.USER)
                .build();
        user.setId(10L);

        ChatRequest originalRequest = new ChatRequest();
        originalRequest.setMessage("Original message");
        originalRequest.setConsentGiven(true);

        ChatRequest mismatchedRequest = new ChatRequest();
        mismatchedRequest.setMessage("Mismatched message");
        mismatchedRequest.setConsentGiven(true);

        String rawKey = "idempotency-key-456";
        String keyHash = sha256(rawKey);

        java.util.Map<String, Object> canonicalPayload = new java.util.LinkedHashMap<>();
        canonicalPayload.put("message", originalRequest.getMessage());
        canonicalPayload.put("conversationId", originalRequest.getConversationId());
        String originalRequestHash = sha256(objectMapper.writeValueAsString(canonicalPayload));

        AiChatIdempotencyRecord completedRecord = AiChatIdempotencyRecord.builder()
                .user(user)
                .keyHash(keyHash)
                .requestHash(originalRequestHash)
                .status("COMPLETED")
                .responseJson("{\"reply\":\"Original reply\",\"conversationId\":1}")
                .expiresAt(Instant.now().plus(Duration.ofHours(24)))
                .build();

        when(familySecurityUtil.getCurrentUser()).thenReturn(user);
        when(idempotencyRecordRepository.findByUserIdAndKeyHash(10L, keyHash)).thenReturn(Optional.of(completedRecord));

        assertThrows(BadRequestException.class, () -> service.sendMessage(mismatchedRequest, rawKey));

        verify(aiQuotaService, never()).checkQuota(any(), any());
        verifyNoInteractions(sessionRepository);
        verifyNoInteractions(messageRepository);
        verifyNoInteractions(aiGatewayClient);
    }

    @Test
    void sendMessage_keyedInProgressRecordNotExpired_throwsDuplicateResourceException() {
        User user = User.builder()
                .email("patient@example.test")
                .passwordHash("hash")
                .fullName("Patient")
                .role(Role.USER)
                .build();
        user.setId(10L);

        ChatRequest request = new ChatRequest();
        request.setMessage("Message in progress");
        request.setConsentGiven(true);

        String rawKey = "idempotency-key-789";
        String keyHash = sha256(rawKey);

        AiChatIdempotencyRecord inProgressRecord = AiChatIdempotencyRecord.builder()
                .user(user)
                .keyHash(keyHash)
                .requestHash("dummy-hash")
                .status("IN_PROGRESS")
                .expiresAt(Instant.now().plus(Duration.ofHours(24)))
                .build();

        when(familySecurityUtil.getCurrentUser()).thenReturn(user);
        when(idempotencyRecordRepository.findByUserIdAndKeyHash(10L, keyHash)).thenReturn(Optional.of(inProgressRecord));

        assertThrows(DuplicateResourceException.class, () -> service.sendMessage(request, rawKey));

        verify(aiQuotaService, never()).checkQuota(any(), any());
        verifyNoInteractions(sessionRepository);
        verifyNoInteractions(messageRepository);
        verifyNoInteractions(aiGatewayClient);
    }

    @Test
    void sendMessage_missingOrOversizedKeyValidation_throwsBadRequestException() {
        User user = User.builder()
                .email("patient@example.test")
                .passwordHash("hash")
                .fullName("Patient")
                .role(Role.USER)
                .build();
        user.setId(10L);

        ChatRequest request = new ChatRequest();
        request.setMessage("Test message");
        request.setConsentGiven(true);

        when(familySecurityUtil.getCurrentUser()).thenReturn(user);

        // Blank key
        assertThrows(BadRequestException.class, () -> service.sendMessage(request, ""));
        assertThrows(BadRequestException.class, () -> service.sendMessage(request, "   "));

        // Key length > 128
        String oversizedKey = "a".repeat(129);
        assertThrows(BadRequestException.class, () -> service.sendMessage(request, oversizedKey));

        verifyNoInteractions(idempotencyRecordRepository);
        verifyNoInteractions(aiQuotaService);
    }

    @Test
    void sendMessage_providerOrQuotaFailure_deletesInProgressClaim() {
        User user = User.builder()
                .email("patient@example.test")
                .passwordHash("hash")
                .fullName("Patient")
                .role(Role.USER)
                .build();
        user.setId(10L);

        ChatRequest request = new ChatRequest();
        request.setMessage("Message that will fail");
        request.setConsentGiven(true);

        String rawKey = "fail-key";
        String keyHash = sha256(rawKey);

        ArgumentCaptor<AiChatIdempotencyRecord> claimCaptor = ArgumentCaptor.forClass(AiChatIdempotencyRecord.class);

        when(familySecurityUtil.getCurrentUser()).thenReturn(user);
        when(idempotencyRecordRepository.findByUserIdAndKeyHash(10L, keyHash)).thenReturn(Optional.empty());
        when(idempotencyRecordRepository.saveAndFlush(claimCaptor.capture())).thenAnswer(invocation -> invocation.getArgument(0));

        // Quota check fails
        doThrow(new RateLimitExceededException("Quota exceeded"))
                .when(aiQuotaService).checkQuota(10L, "chat");

        assertThrows(RateLimitExceededException.class, () -> service.sendMessage(request, rawKey));

        // Verify claim is deleted
        verify(idempotencyRecordRepository).delete(claimCaptor.getValue());
        verify(idempotencyRecordRepository).flush();
    }

    @Test
    void sendMessage_keyedProviderFailure_deletesKeyedUserMessageAndIdempotencyClaim() {
        User user = User.builder()
                .email("patient@example.test")
                .passwordHash("hash")
                .fullName("Patient")
                .role(Role.USER)
                .build();
        user.setId(10L);

        ChatRequest request = new ChatRequest();
        request.setMessage("Provider failure message");
        request.setConsentGiven(true);

        AiChatSession session = AiChatSession.builder()
                .user(user)
                .title("Provider failure message")
                .status("ACTIVE")
                .build();
        session.setId(99L);

        AiChatMessage userMessage = AiChatMessage.builder()
                .session(session)
                .role("USER")
                .content("Provider failure message")
                .build();
        userMessage.setId(501L);

        String rawKey = "provider-fail-key";
        String keyHash = sha256(rawKey);

        ArgumentCaptor<AiChatIdempotencyRecord> claimCaptor = ArgumentCaptor.forClass(AiChatIdempotencyRecord.class);

        when(familySecurityUtil.getCurrentUser()).thenReturn(user);
        when(idempotencyRecordRepository.findByUserIdAndKeyHash(10L, keyHash)).thenReturn(Optional.empty());
        when(idempotencyRecordRepository.saveAndFlush(claimCaptor.capture())).thenAnswer(invocation -> invocation.getArgument(0));

        when(sessionRepository.findByUserIdAndStatus(10L, "ACTIVE")).thenReturn(Optional.of(session));
        when(messageRepository.save(any(AiChatMessage.class))).thenReturn(userMessage);

        doThrow(new UpstreamServiceException("AI service unavailable"))
                .when(aiGatewayClient).chat(request.getMessage(), 99L);

        assertThrows(UpstreamServiceException.class, () -> service.sendMessage(request, rawKey));

        verify(messageRepository).delete(userMessage);
        verify(messageRepository).flush();
        verify(idempotencyRecordRepository).delete(claimCaptor.getValue());
        verify(idempotencyRecordRepository).flush();
    }

    @Test
    void sendMessage_keyedUniqueRace_replaysCompletedResponseWithoutSideEffects() throws Exception {
        User user = User.builder()
                .email("patient@example.test")
                .passwordHash("hash")
                .fullName("Patient")
                .role(Role.USER)
                .build();
        user.setId(10L);

        ChatRequest request = new ChatRequest();
        request.setMessage("Race condition message");
        request.setConsentGiven(true);

        String rawKey = "race-key-999";
        String keyHash = sha256(rawKey);

        ChatResponse cachedChatResponse = ChatResponse.builder()
                .reply("Replayed response from unique race")
                .conversationId(88L)
                .build();

        java.util.Map<String, Object> canonicalPayload = new java.util.LinkedHashMap<>();
        canonicalPayload.put("message", request.getMessage());
        canonicalPayload.put("conversationId", request.getConversationId());
        String requestHash = sha256(objectMapper.writeValueAsString(canonicalPayload));

        AiChatIdempotencyRecord racedCompletedRecord = AiChatIdempotencyRecord.builder()
                .user(user)
                .keyHash(keyHash)
                .requestHash(requestHash)
                .status("COMPLETED")
                .responseJson(objectMapper.writeValueAsString(cachedChatResponse))
                .conversationId(88L)
                .expiresAt(Instant.now().plus(Duration.ofHours(24)))
                .build();

        when(familySecurityUtil.getCurrentUser()).thenReturn(user);
        when(idempotencyRecordRepository.findByUserIdAndKeyHash(10L, keyHash))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(racedCompletedRecord));
        when(idempotencyRecordRepository.saveAndFlush(any(AiChatIdempotencyRecord.class)))
                .thenThrow(new DataIntegrityViolationException("Unique key constraint violation"));

        ChatResponse response = service.sendMessage(request, rawKey);

        assertEquals("Replayed response from unique race", response.getReply());
        assertEquals(88L, response.getConversationId());

        verify(aiQuotaService, never()).checkQuota(any(), any());
        verifyNoInteractions(sessionRepository);
        verifyNoInteractions(messageRepository);
        verifyNoInteractions(aiGatewayClient);
    }

    @Test
    void sendMessage_replaysCompletedRequestBeforeRecheckingClosedSession() throws Exception {
        User user = User.builder()
                .email("patient@example.test")
                .passwordHash("hash")
                .fullName("Patient")
                .role(Role.USER)
                .build();
        user.setId(10L);

        ChatRequest request = new ChatRequest();
        request.setMessage("Replay this response");
        request.setConversationId(88L);
        request.setConsentGiven(true);

        String rawKey = "replay-closed-session-key";
        String keyHash = sha256(rawKey);
        java.util.Map<String, Object> canonicalPayload = new java.util.LinkedHashMap<>();
        canonicalPayload.put("message", request.getMessage());
        canonicalPayload.put("conversationId", request.getConversationId());
        String requestHash = sha256(objectMapper.writeValueAsString(canonicalPayload));

        AiChatIdempotencyRecord completedRecord = AiChatIdempotencyRecord.builder()
                .user(user)
                .keyHash(keyHash)
                .requestHash(requestHash)
                .status("COMPLETED")
                .responseJson(objectMapper.writeValueAsString(ChatResponse.builder()
                        .reply("Previously completed")
                        .conversationId(88L)
                        .build()))
                .conversationId(88L)
                .expiresAt(Instant.now().plus(Duration.ofHours(24)))
                .build();

        when(familySecurityUtil.getCurrentUser()).thenReturn(user);
        when(idempotencyRecordRepository.findByUserIdAndKeyHash(10L, keyHash))
                .thenReturn(Optional.of(completedRecord));

        ChatResponse response = service.sendMessage(request, rawKey);

        assertEquals("Previously completed", response.getReply());
        assertEquals(88L, response.getConversationId());
        verify(aiQuotaService, never()).checkQuota(any(), any());
        verifyNoInteractions(sessionRepository, messageRepository, aiGatewayClient);
    }
    @Test
    void sendMessage_missingOrFalseConsent_throwsBadRequestAndDoesNotCheckQuotaOrCallGateway() {
        ChatRequest falseConsentRequest = new ChatRequest();
        falseConsentRequest.setMessage("Test message");
        falseConsentRequest.setConsentGiven(false);

        assertThrows(BadRequestException.class, () -> service.sendMessage(falseConsentRequest));

        ChatRequest nullConsentRequest = new ChatRequest();
        nullConsentRequest.setMessage("Test message");

        assertThrows(BadRequestException.class, () -> service.sendMessage(nullConsentRequest));

        verifyNoInteractions(aiQuotaService);
        verifyNoInteractions(sessionRepository);
        verifyNoInteractions(messageRepository);
        verifyNoInteractions(aiGatewayClient);
    }

    @Test
    void sendMessage_blankMessage_failsBeforeAuthenticationQuotaOrPersistence() {
        ChatRequest request = new ChatRequest();
        request.setMessage("   ");
        request.setConsentGiven(true);

        assertThrows(BadRequestException.class, () -> service.sendMessage(request));

        verifyNoInteractions(familySecurityUtil, aiQuotaService, sessionRepository, messageRepository, aiGatewayClient);
    }

    @Test
    void sendMessage_oversizedMessage_failsBeforeAuthenticationQuotaOrPersistence() {
        ChatRequest request = new ChatRequest();
        request.setMessage("x".repeat(4001));
        request.setConsentGiven(true);

        assertThrows(BadRequestException.class, () -> service.sendMessage(request));

        verifyNoInteractions(familySecurityUtil, aiQuotaService, sessionRepository, messageRepository, aiGatewayClient);
    }

    private String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : bytes) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
