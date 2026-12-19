package com.medicare.backend.features.aichat.service.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.medicare.backend.core.api.PageResponse;
import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.core.exception.ResourceNotFoundException;
import com.medicare.backend.core.exception.UpstreamServiceException;
import com.medicare.backend.features.ai.AiGatewayClient;
import com.medicare.backend.features.aichat.dto.request.ChatRequest;
import com.medicare.backend.features.aichat.dto.request.ChatV2GatewayRequest;
import com.medicare.backend.features.aichat.dto.response.AiChatMessageResponse;
import com.medicare.backend.features.aichat.dto.response.AiChatProfileContext;
import com.medicare.backend.features.aichat.dto.response.ChatV2GatewayResponse;
import com.medicare.backend.features.aichat.dto.response.ChatV2Response;
import com.medicare.backend.features.aichat.entity.AiChatMessage;
import com.medicare.backend.features.aichat.entity.AiChatSession;
import com.medicare.backend.features.aichat.enums.ChatMode;
import com.medicare.backend.features.aichat.exception.AiChatContextMismatchException;
import com.medicare.backend.features.aichat.repository.AiChatMessageRepository;
import com.medicare.backend.features.aichat.repository.AiChatSessionRepository;
import com.medicare.backend.features.aichat.service.AiChatAuthorization;
import com.medicare.backend.features.aichat.service.AiChatEmergencyGuard;
import com.medicare.backend.features.aichat.service.AiChatInputSanitizer;
import com.medicare.backend.features.aichat.service.AiChatOutputSafetyFilter;
import com.medicare.backend.features.aichat.service.KnowledgeEntry;
import com.medicare.backend.features.aichat.service.KnowledgeRetriever;
import com.medicare.backend.features.aichat.dto.request.ChatV2KnowledgeSnippet;
import com.medicare.backend.features.aichat.dto.request.ChatV2HistoryTurn;
import com.medicare.backend.features.aichat.service.AiChatPolicyService;
import com.medicare.backend.features.aichat.service.AiChatSendClaim;
import com.medicare.backend.features.aichat.service.AiChatSendPersistenceService;
import com.medicare.backend.features.aichat.service.AiChatService;
import com.medicare.backend.features.aichat.service.AiChatV2OutputValidator;
import com.medicare.backend.features.aichat.service.ProfileContextBuilder;
import com.medicare.backend.features.aichat.service.ValidatedChatV2Output;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.family.util.FamilySecurityUtil;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
@Transactional(readOnly = true)
public class ProviderAiChatServiceImpl implements AiChatService {

    private static final int MAX_MESSAGE_LENGTH = 4000;

    private final FamilySecurityUtil familySecurityUtil;
    private final AiChatSessionRepository sessionRepository;
    private final AiChatMessageRepository messageRepository;
    private final AiChatPolicyService policyService;
    private final ProfileContextBuilder profileContextBuilder;
    private final AiChatSendPersistenceService sendPersistenceService;
    private final AiChatV2OutputValidator outputValidator;
    private final AiGatewayClient aiGatewayClient;
    private final ObjectMapper objectMapper;
    private final AiChatEmergencyGuard emergencyGuard;
    private final AiChatInputSanitizer inputSanitizer;
    private final AiChatOutputSafetyFilter outputSafetyFilter;
    private final KnowledgeRetriever knowledgeRetriever;

    public ProviderAiChatServiceImpl(
            FamilySecurityUtil familySecurityUtil,
            AiChatSessionRepository sessionRepository,
            AiChatMessageRepository messageRepository,
            AiChatPolicyService policyService,
            ProfileContextBuilder profileContextBuilder,
            AiChatSendPersistenceService sendPersistenceService,
            AiChatV2OutputValidator outputValidator,
            AiGatewayClient aiGatewayClient,
            ObjectMapper objectMapper,
            AiChatEmergencyGuard emergencyGuard,
            AiChatInputSanitizer inputSanitizer,
            AiChatOutputSafetyFilter outputSafetyFilter,
            KnowledgeRetriever knowledgeRetriever) {
        this.familySecurityUtil = familySecurityUtil;
        this.sessionRepository = sessionRepository;
        this.messageRepository = messageRepository;
        this.policyService = policyService;
        this.profileContextBuilder = profileContextBuilder;
        this.sendPersistenceService = sendPersistenceService;
        this.outputValidator = outputValidator;
        this.aiGatewayClient = aiGatewayClient;
        this.objectMapper = objectMapper;
        this.emergencyGuard = emergencyGuard;
        this.inputSanitizer = inputSanitizer;
        this.outputSafetyFilter = outputSafetyFilter;
        this.knowledgeRetriever = knowledgeRetriever;
    }

    @Override
    public ChatV2Response sendMessage(ChatRequest request) {
        return sendMessage(request, null);
    }

    /** The provider wait must never inherit a transaction from this orchestration method. */
    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public ChatV2Response sendMessage(ChatRequest request, String idempotencyKey) {
        String normalizedKey = validateRequest(request, idempotencyKey);
        User currentUser = familySecurityUtil.getCurrentUser();
        AiChatAuthorization authorization = policyService.authorizeRequest(
                currentUser, request.getMode(), request.getProfileId());

        if (request.getConversationId() != null) {
            AiChatSession session = findOwnedSession(request.getConversationId(), currentUser.getId());
            AiChatAuthorization sessionAuthorization = policyService.authorizeSession(currentUser, session);
            validateSessionBinding(request, session, authorization, sessionAuthorization);
        }

        String keyHash = sha256(normalizedKey);
        // Idempotency follows what the user typed; everything stored or sent uses the redacted text.
        String requestHash = requestHash(request, currentUser, authorization);
        AiChatInputSanitizer.Result sanitized = inputSanitizer.sanitize(request.getMessage());
        String message = sanitized.text();
        AiChatSendClaim claim = sendPersistenceService.claimAndOpen(
                currentUser, request, authorization, keyHash, requestHash);

        if (claim.replay()) {
            return replayAfterAuthorization(currentUser, request, authorization, claim);
        }

        boolean outboundCallStarted = false;
        try {
            AiChatSession session = findOwnedSession(claim.conversationId(), currentUser.getId());
            AiChatAuthorization beforeContextAuthorization = authorizeCurrentSession(
                    currentUser, request, session, claim.contextEpoch());
            AiChatProfileContext profileContext = profileContextBuilder.build(beforeContextAuthorization);

            AiChatSession outboundSession = findOwnedSession(claim.conversationId(), currentUser.getId());
            AiChatAuthorization beforeOutboundAuthorization = authorizeCurrentSession(
                    currentUser, request, outboundSession, claim.contextEpoch());
            requireSameAuthorization(beforeContextAuthorization, beforeOutboundAuthorization);

            // The current turn is not stored yet, so it never appears in its own history.
            List<ChatV2HistoryTurn> history = historyFor(claim.conversationId());
            List<KnowledgeEntry> knowledge = knowledgeRetriever.retrieve(message, lastUserTurn(history));
            List<ChatV2KnowledgeSnippet> snippets = knowledge.stream()
                    .map(entry -> new ChatV2KnowledgeSnippet(entry.ref(), entry.title(), entry.text()))
                    .toList();
            ChatV2GatewayRequest gatewayRequest = new ChatV2GatewayRequest(
                    ChatV2GatewayRequest.SCHEMA_VERSION,
                    request.getMode().name(),
                    message,
                    ChatV2GatewayRequest.LOCALE,
                    snippets,
                    profileContext,
                    history);

            // This is the last policy check before network I/O. No database transaction is open here.
            outboundCallStarted = true;
            ValidatedChatV2Output validated;
            try {
                ChatV2GatewayResponse gatewayResponse = aiGatewayClient.chatV2(gatewayRequest);
                validated = emergencyGuard.enforce(message, outputSafetyFilter.filter(
                        outputValidator.validate(gatewayResponse, request.getMode(), profileContext, knowledge),
                        profileContext));
            } catch (RuntimeException aiFailure) {
                // A question with emergency signs still gets the emergency answer
                // when the AI service is down or answers out of contract.
                if (!emergencyGuard.isEmergency(message)) {
                    throw aiFailure;
                }
                validated = emergencyGuard.fallback();
            }
            if (sanitized.redacted()) {
                validated = withSafety(validated, validated.structured().safety().withInputRedacted());
            }

            ChatV2Response response = ChatV2Response.builder()
                    .conversationId(claim.conversationId())
                    .modeApplied(request.getMode())
                    .contextProfileId(request.getMode() == ChatMode.PROFILE ? request.getProfileId() : null)
                    .reply(validated.reply())
                    .structured(validated.structured())
                    .sources(validated.sources())
                    .build();
            ChatV2Response persisted = sendPersistenceService.persistCompletedSend(
                    currentUser,
                    claim.conversationId(),
                    claim.contextEpoch(),
                    keyHash,
                    requestHash,
                    message,
                    response);

            AiChatSession returnSession = findOwnedSession(claim.conversationId(), currentUser.getId());
            authorizeCurrentSession(currentUser, request, returnSession, claim.contextEpoch());
            validateResponseScope(persisted, request, claim.conversationId());
            return persisted;
        } catch (RuntimeException exception) {
            if (!outboundCallStarted) {
                try {
                    sendPersistenceService.releaseBeforeOutbound(currentUser.getId(), keyHash, requestHash);
                } catch (RuntimeException cleanupFailure) {
                    exception.addSuppressed(cleanupFailure);
                }
            }
            throw exception;
        }
    }

    @Override
    public PageResponse<AiChatMessageResponse> getSessionMessages(Long sessionId, Pageable pageable) {
        if (sessionId == null || sessionId <= 0) {
            throw BadRequestException.internal("Mã phiên trò chuyện không hợp lệ");
        }
        User currentUser = familySecurityUtil.getCurrentUser();
        AiChatSession session = sessionRepository.findByIdAndUserId(sessionId, currentUser.getId())
                .orElseThrow(() -> new ResourceNotFoundException("AiChatSession", sessionId));
        policyService.authorizeSession(currentUser, session);

        Page<AiChatMessageResponse> page = messageRepository
                .findBySessionIdOrderByCreatedAtDescIdDesc(sessionId, pageable)
                .map(this::toResponse);
        return PageResponse.of(page);
    }

    private ChatV2Response replayAfterAuthorization(
            User user,
            ChatRequest request,
            AiChatAuthorization initialAuthorization,
            AiChatSendClaim claim) {
        if (claim.conversationId() == null || claim.cachedResponse() == null) {
            throw new UpstreamServiceException("Stored AI chat response is unavailable.");
        }
        AiChatSession session = findOwnedSession(claim.conversationId(), user.getId());
        AiChatAuthorization authorization = authorizeCurrentSession(user, request, session, session.getContextEpoch());
        validateSessionBinding(request, session, initialAuthorization, authorization);
        AiChatProfileContext currentContext = profileContextBuilder.build(authorization);

        AiChatSession returnSession = findOwnedSession(claim.conversationId(), user.getId());
        AiChatAuthorization returnAuthorization = authorizeCurrentSession(
                user, request, returnSession, session.getContextEpoch());
        requireSameAuthorization(authorization, returnAuthorization);
        ValidatedChatV2Output validated = emergencyGuard.enforce(inputSanitizer.sanitize(request.getMessage()).text(),
                outputValidator.validateCached(claim.cachedResponse(), request.getMode(), currentContext));

        ChatV2Response response = ChatV2Response.builder()
                .conversationId(claim.conversationId())
                .messageId(claim.cachedResponse().getMessageId())
                .modeApplied(request.getMode())
                .contextProfileId(request.getMode() == ChatMode.PROFILE ? request.getProfileId() : null)
                .reply(validated.reply())
                .structured(validated.structured())
                .sources(validated.sources())
                .build();
        validateResponseScope(response, request, claim.conversationId());
        return response;
    }

    private static String lastUserTurn(List<ChatV2HistoryTurn> history) {
        for (int index = history.size() - 1; index >= 0; index--) {
            if ("user".equals(history.get(index).role())) {
                return history.get(index).content();
            }
        }
        return null;
    }

    private List<ChatV2HistoryTurn> historyFor(Long sessionId) {
        List<AiChatMessage> newestFirst = messageRepository.findTop12BySessionIdOrderByCreatedAtDescIdDesc(sessionId);
        List<ChatV2HistoryTurn> history = new java.util.ArrayList<>(newestFirst.size());
        for (int index = newestFirst.size() - 1; index >= 0; index--) {
            AiChatMessage message = newestFirst.get(index);
            String content = message.getContent();
            if (content == null || content.isBlank()) {
                continue;
            }
            if (content.length() > ChatV2GatewayRequest.MAX_HISTORY_CONTENT) {
                content = content.substring(0, ChatV2GatewayRequest.MAX_HISTORY_CONTENT);
            }
            history.add(new ChatV2HistoryTurn("USER".equals(message.getRole()) ? "user" : "assistant", content));
        }
        return List.copyOf(history);
    }

    private static ValidatedChatV2Output withSafety(
            ValidatedChatV2Output output, com.medicare.backend.features.aichat.dto.response.ChatV2SafetyResponse safety) {
        com.medicare.backend.features.aichat.dto.response.ChatV2StructuredResponse structured = output.structured();
        return new ValidatedChatV2Output(output.reply(),
                new com.medicare.backend.features.aichat.dto.response.ChatV2StructuredResponse(
                        structured.schemaVersion(), structured.intent(), structured.summary(), structured.advice(),
                        structured.riskLevel(), structured.followUpQuestions(), structured.recommendedActions(),
                        safety, structured.sourceRefs()),
                output.sources());
    }

    private AiChatAuthorization authorizeCurrentSession(
            User user,
            ChatRequest request,
            AiChatSession session,
            Long expectedContextEpoch) {
        if (!Objects.equals(expectedContextEpoch, session.getContextEpoch())) {
            throw new AiChatContextMismatchException();
        }
        AiChatAuthorization authorization = policyService.authorizeSession(user, session);
        validateSessionBinding(request, session, authorization, authorization);
        return authorization;
    }

    private void validateSessionBinding(
            ChatRequest request,
            AiChatSession session,
            AiChatAuthorization requestAuthorization,
            AiChatAuthorization sessionAuthorization) {
        Long sessionProfileId = session.getSubjectProfile() == null ? null : session.getSubjectProfile().getId();
        Long requestedProfileId = request.getMode() == ChatMode.PROFILE ? request.getProfileId() : null;
        Long boundProfileId = request.getMode() == ChatMode.PROFILE ? sessionProfileId : null;
        if (!Objects.equals(session.getMode(), request.getMode().name())
                || !Objects.equals(requestedProfileId, boundProfileId)
                || !Objects.equals(session.getFamily() == null ? null : session.getFamily().getId(),
                        requestAuthorization.familyId())
                || !Objects.equals(requestAuthorization.familyId(), sessionAuthorization.familyId())
                || !Objects.equals(consentId(requestAuthorization.messageConsent()),
                        consentId(sessionAuthorization.messageConsent()))
                || !Objects.equals(consentId(requestAuthorization.profileConsent()),
                        consentId(sessionAuthorization.profileConsent()))) {
            throw new AiChatContextMismatchException();
        }
    }

    private void requireSameAuthorization(AiChatAuthorization first, AiChatAuthorization second) {
        if (!Objects.equals(first.familyId(), second.familyId())
                || !Objects.equals(consentId(first.messageConsent()), consentId(second.messageConsent()))
                || !Objects.equals(consentId(first.profileConsent()), consentId(second.profileConsent()))) {
            throw new AiChatContextMismatchException();
        }
    }

    private void validateResponseScope(ChatV2Response response, ChatRequest request, Long conversationId) {
        Long expectedProfileId = request.getMode() == ChatMode.PROFILE ? request.getProfileId() : null;
        if (response == null
                || !Objects.equals(response.getConversationId(), conversationId)
                || response.getMessageId() == null
                || !Objects.equals(response.getModeApplied(), request.getMode())
                || !Objects.equals(response.getContextProfileId(), expectedProfileId)
                || response.getStructured() == null
                || !"chat.v2".equals(response.getStructured().schemaVersion())) {
            throw new UpstreamServiceException("AI service returned an invalid chat.v2 response.");
        }
    }

    private AiChatSession findOwnedSession(Long sessionId, Long userId) {
        return sessionRepository.findByIdAndUserId(sessionId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("AiChatSession", sessionId));
    }

    private String validateRequest(ChatRequest request, String idempotencyKey) {
        if (request == null) {
            throw BadRequestException.internal("Chat request is required");
        }
        if (request.getMessage() == null || request.getMessage().isBlank()) {
            throw BadRequestException.internal("Nội dung chat không được để trống");
        }
        if (request.getMessage().length() > MAX_MESSAGE_LENGTH) {
            throw BadRequestException.internal("Nội dung chat không được vượt quá " + MAX_MESSAGE_LENGTH + " ký tự");
        }
        if (idempotencyKey == null || idempotencyKey.isBlank() || idempotencyKey.trim().length() > 128) {
            throw BadRequestException.internal("X-Idempotency-Key must be non-blank and at most 128 characters");
        }
        ChatMode mode = request.getMode();
        Long profileId = request.getProfileId();
        if (mode == null
                || (mode == ChatMode.GENERAL && profileId != null)
                || (mode == ChatMode.PROFILE && (profileId == null || profileId <= 0))) {
            throw BadRequestException.internal("Chat mode and profile scope do not match");
        }
        if (request.getConversationId() != null && request.getConversationId() <= 0) {
            throw BadRequestException.internal("Conversation ID is invalid");
        }
        return idempotencyKey.trim();
    }

    private String requestHash(ChatRequest request, User user, AiChatAuthorization authorization) {
        Map<String, Object> binding = new LinkedHashMap<>();
        binding.put("userId", user.getId());
        binding.put("familyId", authorization.familyId());
        binding.put("mode", request.getMode().name());
        binding.put("profileId", request.getProfileId());
        binding.put("sessionId", request.getConversationId());
        binding.put("noticeVersion", authorization.messageConsent().getNoticeVersion());
        binding.put("messageConsentId", consentId(authorization.messageConsent()));
        binding.put("profileConsentId", consentId(authorization.profileConsent()));
        binding.put("messageHash", sha256(request.getMessage()));
        try {
            return sha256(objectMapper.writeValueAsString(binding));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not canonicalize AI chat request", exception);
        }
    }

    private Long consentId(com.medicare.backend.features.aichat.entity.AiChatConsent consent) {
        return consent == null ? null : consent.getId();
    }

    private String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder result = new StringBuilder(64);
            for (byte item : digest) {
                result.append(String.format("%02x", item));
            }
            return result.toString();
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private AiChatMessageResponse toResponse(AiChatMessage message) {
        return AiChatMessageResponse.builder()
                .id(message.getId())
                .sessionId(message.getSession() == null ? null : message.getSession().getId())
                .role(message.getRole())
                .content(message.getContent())
                .createdAt(message.getCreatedAt())
                .build();
    }
}
