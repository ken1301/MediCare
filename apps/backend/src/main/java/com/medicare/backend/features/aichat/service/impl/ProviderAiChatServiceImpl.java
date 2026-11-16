package com.medicare.backend.features.aichat.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.medicare.backend.core.api.PageResponse;
import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.core.exception.DuplicateResourceException;
import com.medicare.backend.core.exception.ResourceNotFoundException;
import com.medicare.backend.features.ai.AiGatewayClient;
import com.medicare.backend.features.ai.AiQuotaService;
import com.medicare.backend.features.aichat.dto.request.ChatRequest;
import com.medicare.backend.features.aichat.dto.response.AiChatMessageResponse;
import com.medicare.backend.features.aichat.dto.response.AiChatSessionResponse;
import com.medicare.backend.features.aichat.dto.response.ChatResponse;
import com.medicare.backend.features.aichat.dto.response.StructuredChatPayloadResponse;
import com.medicare.backend.features.aichat.entity.AiChatIdempotencyRecord;
import com.medicare.backend.features.aichat.entity.AiChatMessage;
import com.medicare.backend.features.aichat.entity.AiChatSession;
import com.medicare.backend.features.aichat.repository.AiChatIdempotencyRecordRepository;
import com.medicare.backend.features.aichat.repository.AiChatMessageRepository;
import com.medicare.backend.features.aichat.repository.AiChatSessionRepository;
import com.medicare.backend.features.aichat.service.AiChatService;
import com.medicare.backend.features.aichat.service.AiChatConsentService;
import com.medicare.backend.features.aichat.entity.AiChatConsent;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.family.util.FamilySecurityUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class ProviderAiChatServiceImpl implements AiChatService {

    private static final int MAX_MESSAGE_LENGTH = 4000;

    private final FamilySecurityUtil familySecurityUtil;
    private final AiChatSessionRepository sessionRepository;
    private final AiChatMessageRepository messageRepository;
    private final AiGatewayClient aiGatewayClient;
    private final AiQuotaService aiQuotaService;
    private final AiChatConsentService consentService;
    private final AiChatIdempotencyRecordRepository idempotencyRecordRepository;
    private final ObjectMapper objectMapper;

    @Autowired
    public ProviderAiChatServiceImpl(
            FamilySecurityUtil familySecurityUtil,
            AiChatSessionRepository sessionRepository,
            AiChatMessageRepository messageRepository,
            AiGatewayClient aiGatewayClient,
            AiQuotaService aiQuotaService,
            AiChatConsentService consentService,
            AiChatIdempotencyRecordRepository idempotencyRecordRepository,
            ObjectMapper objectMapper
    ) {
        this.familySecurityUtil = familySecurityUtil;
        this.sessionRepository = sessionRepository;
        this.messageRepository = messageRepository;
        this.aiGatewayClient = aiGatewayClient;
        this.aiQuotaService = aiQuotaService;
        this.consentService = consentService;
        this.idempotencyRecordRepository = idempotencyRecordRepository;
        this.objectMapper = objectMapper != null ? objectMapper : new ObjectMapper();
    }

    public ProviderAiChatServiceImpl(
            FamilySecurityUtil familySecurityUtil,
            AiChatSessionRepository sessionRepository,
            AiChatMessageRepository messageRepository,
            AiGatewayClient aiGatewayClient,
            AiQuotaService aiQuotaService
    ) {
        this(familySecurityUtil, sessionRepository, messageRepository, aiGatewayClient, aiQuotaService, null, null, new ObjectMapper());
    }

    public ProviderAiChatServiceImpl(
            FamilySecurityUtil familySecurityUtil,
            AiChatSessionRepository sessionRepository,
            AiChatMessageRepository messageRepository,
            AiGatewayClient aiGatewayClient,
            AiQuotaService aiQuotaService,
            AiChatIdempotencyRecordRepository idempotencyRecordRepository,
            ObjectMapper objectMapper
    ) {
        this(familySecurityUtil, sessionRepository, messageRepository, aiGatewayClient, aiQuotaService,
                null, idempotencyRecordRepository, objectMapper);
    }

    @Override
    public ChatResponse sendMessage(ChatRequest request) {
        return sendMessage(request, null);
    }

    @Override
    public ChatResponse sendMessage(ChatRequest request, String idempotencyKey) {
        if (request == null) throw BadRequestException.internal("Chat request is required");
        if (request.getMessage() == null || request.getMessage().trim().isEmpty()) {
            throw BadRequestException.internal("Nội dung chat không được để trống");
        }
        if (request.getMessage().length() > MAX_MESSAGE_LENGTH) {
            throw BadRequestException.internal("Nội dung chat không được vượt quá " + MAX_MESSAGE_LENGTH + " ký tự");
        }
        if (!"GENERAL".equals(request.getMode())) {
            throw new BadRequestException("Hiện chỉ hỗ trợ chế độ tư vấn chung.");
        }
        if (idempotencyKey == null || idempotencyKey.isBlank() || idempotencyKey.trim().length() > 128) {
            throw new BadRequestException("X-Idempotency-Key là bắt buộc và tối đa 128 ký tự.");
        }

        User currentUser = familySecurityUtil.getCurrentUser();
        AiChatConsent activeConsent = consentService == null ? null : consentService.requireCurrentGrant(currentUser.getId());

        String trimmedKey = idempotencyKey.trim();
        if (trimmedKey.isEmpty() || trimmedKey.length() > 128) {
            throw BadRequestException.internal("X-Idempotency-Key must be non-blank and at most 128 characters");
        }

        String keyHash = sha256Hex("POST:/chat/send:" + trimmedKey);
        String requestHash = computeRequestHash(request, activeConsent == null ? null : activeConsent.getNoticeVersion());

        if (idempotencyRecordRepository != null) {
            Optional<AiChatIdempotencyRecord> existingOpt = idempotencyRecordRepository.findByUserIdAndKeyHash(currentUser.getId(), keyHash);
            if (existingOpt.isPresent()) {
                Optional<ChatResponse> cachedResponse = evaluateRecord(existingOpt.get(), requestHash);
                if (cachedResponse.isPresent()) {
                    return cachedResponse.get();
                }
            }
        }

        AiChatSession requestedSession = resolveRequestedSession(currentUser, request);

        AiChatIdempotencyRecord claim = null;
        if (idempotencyRecordRepository != null) {
            try {
                claim = idempotencyRecordRepository.saveAndFlush(AiChatIdempotencyRecord.builder()
                        .user(currentUser)
                        .keyHash(keyHash)
                        .requestHash(requestHash)
                        .status("IN_PROGRESS")
                        .expiresAt(Instant.now().plus(Duration.ofHours(24)))
                        .build());
            } catch (DataIntegrityViolationException e) {
                Optional<AiChatIdempotencyRecord> racedOpt = idempotencyRecordRepository.findByUserIdAndKeyHash(currentUser.getId(), keyHash);
                if (racedOpt.isPresent()) {
                    Optional<ChatResponse> racedResponse = evaluateRecord(racedOpt.get(), requestHash);
                    if (racedResponse.isPresent()) {
                        return racedResponse.get();
                    }
                }
                throw e;
            }
        }

        java.util.List<AiChatMessage> trackedMessages = new java.util.ArrayList<>();
        try {
            aiQuotaService.checkQuota(currentUser.getId(), AiQuotaService.OPERATION_CHAT);
            ChatResponse response = executeChatFlow(currentUser, request, trackedMessages, requestedSession);
            final AiChatIdempotencyRecord claimForFinalize = claim;
            java.util.function.Supplier<ChatResponse> finalizeAction = () -> {
                finalizeChatFlow(currentUser, response, trackedMessages, claimForFinalize);
                return response;
            };
            return consentService != null && activeConsent != null
                    ? consentService.finalizeWithCurrentGrant(activeConsent.getId(), currentUser.getId(), finalizeAction)
                    : finalizeAction.get();
        } catch (Exception e) {
            if (!trackedMessages.isEmpty() && messageRepository != null) {
                try {
                    for (AiChatMessage msg : trackedMessages) {
                        messageRepository.delete(msg);
                    }
                    messageRepository.flush();
                } catch (Exception ignored) {
                }
            }
            if (claim != null && idempotencyRecordRepository != null) {
                try {
                    idempotencyRecordRepository.delete(claim);
                    idempotencyRecordRepository.flush();
                } catch (Exception ignored) {
                }
            }
            throw e;
        }
    }

    private Optional<ChatResponse> evaluateRecord(AiChatIdempotencyRecord record, String requestHash) {
        if (record.getExpiresAt() != null && !record.getExpiresAt().isAfter(Instant.now())) {
            if (idempotencyRecordRepository != null) {
                idempotencyRecordRepository.delete(record);
                idempotencyRecordRepository.flush();
            }
            return Optional.empty();
        }
        if ("COMPLETED".equals(record.getStatus())) {
            if (requestHash.equals(record.getRequestHash())) {
                try {
                    return Optional.of(objectMapper.readValue(record.getResponseJson(), ChatResponse.class));
                } catch (Exception e) {
                    throw new IllegalStateException("Failed to deserialize cached response", e);
                }
            } else {
                throw BadRequestException.internal("Payload hash mismatch for idempotency key");
            }
        } else if ("IN_PROGRESS".equals(record.getStatus())) {
            throw new DuplicateResourceException("Yêu cầu đang được xử lý, vui lòng thử lại sau.");
        }
        return Optional.empty();
    }

    private AiChatSession resolveRequestedSession(User currentUser, ChatRequest request) {
        if (request.getConversationId() == null) {
            return null;
        }

        AiChatSession session = sessionRepository
                .findByIdAndUserId(request.getConversationId(), currentUser.getId())
                .orElseThrow(() -> new ResourceNotFoundException("AiChatSession", request.getConversationId()));

        if (!"ACTIVE".equals(session.getStatus())) {
            throw new BadRequestException("Cuộc trò chuyện không còn hoạt động");
        }
        return session;
    }

    private ChatResponse executeChatFlow(
            User currentUser,
            ChatRequest request,
            java.util.List<AiChatMessage> trackedMessages,
            AiChatSession requestedSession
    ) {
        AiChatSession session = requestedSession != null
                ? requestedSession
                : sessionRepository
                .findTopByUserIdAndStatusOrderByUpdatedAtDescIdDesc(currentUser.getId(), "ACTIVE")
                .orElseGet(() -> sessionRepository.save(AiChatSession.builder()
                        .user(currentUser)
                        .title(createTitle(request.getMessage()))
                        .status("ACTIVE")
                        .build()));

        List<AiChatMessage> recentMessages = messageRepository.findTop8BySessionIdOrderByCreatedAtDescIdDesc(session.getId());
        Collections.reverse(recentMessages);
        List<Map<String, String>> history = new ArrayList<>();
        for (AiChatMessage prior : recentMessages) {
            if (prior.getContent() == null || prior.getContent().isBlank() || prior.getContent().length() > 4000) continue;
            history.add(Map.of("role", prior.getRole().equals("ASSISTANT") ? "assistant" : "user", "content", prior.getContent()));
        }

        session.setUpdatedAt(Instant.now());
        sessionRepository.save(session);
        AiChatMessage userMessage = messageRepository.save(AiChatMessage.builder()
                .session(session)
                .role("USER")
                .content(request.getMessage())
                .build());
        if (trackedMessages != null) {
            trackedMessages.add(userMessage);
        }

        if (consentService != null) consentService.requireCurrentGrant(currentUser.getId());
        ChatResponse response = history.isEmpty()
                ? aiGatewayClient.chat(request.getMessage(), session.getId())
                : aiGatewayClient.chat(request.getMessage(), session.getId(), history);

        response.setConversationId(session.getId());
        return response;
    }

    private void finalizeChatFlow(
            User currentUser,
            ChatResponse response,
            java.util.List<AiChatMessage> trackedMessages,
            AiChatIdempotencyRecord claim
    ) {
        Optional<AiChatSession> currentSessionOpt = consentService == null
                ? sessionRepository.findByIdAndUserId(response.getConversationId(), currentUser.getId())
                : sessionRepository.findByIdAndUserIdForShare(response.getConversationId(), currentUser.getId());
        AiChatSession currentSession = currentSessionOpt
                .filter(item -> "ACTIVE".equals(item.getStatus()))
                .orElseThrow(() -> new ResourceNotFoundException("AiChatSession", response.getConversationId()));

        AiChatMessage assistantMessage = messageRepository.save(AiChatMessage.builder()
                .session(currentSession)
                .role("ASSISTANT")
                .content(response.getReply())
                .structuredResponseJson(serializeStructured(response.getStructured()))
                .build());
        trackedMessages.add(assistantMessage);

        currentSession.setUpdatedAt(Instant.now());
        sessionRepository.save(currentSession);

        if (claim != null && idempotencyRecordRepository != null) {
            try {
                claim.setResponseJson(objectMapper.writeValueAsString(response));
            } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
                throw new IllegalStateException("Failed to serialize response", e);
            }
            claim.setStatus("COMPLETED");
            claim.setConversationId(response.getConversationId());
            claim.setExpiresAt(Instant.now().plus(Duration.ofHours(24)));
            idempotencyRecordRepository.save(claim);
        }
    }

    private String computeRequestHash(ChatRequest request, String noticeVersion) {
        try {
            java.util.Map<String, Object> canonicalPayload = new java.util.LinkedHashMap<>();
            canonicalPayload.put("message", request.getMessage());
            canonicalPayload.put("mode", request.getMode());
            canonicalPayload.put("conversationId", request.getConversationId());
            canonicalPayload.put("noticeVersion", noticeVersion);
            String jsonStr = objectMapper.writeValueAsString(canonicalPayload);
            return sha256Hex(jsonStr);
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize canonical request payload", e);
        }
    }

    @Override
    public PageResponse<AiChatMessageResponse> getSessionMessages(Long sessionId, Pageable pageable) {
        if (sessionId == null || sessionId <= 0) {
            throw BadRequestException.internal("Mã phiên trò chuyện không hợp lệ");
        }
        User currentUser = familySecurityUtil.getCurrentUser();
        sessionRepository.findByIdAndUserId(sessionId, currentUser.getId())
                .orElseThrow(() -> new ResourceNotFoundException("AiChatSession", sessionId));
        Page<AiChatMessageResponse> page = messageRepository
                .findBySessionIdOrderByCreatedAtDescIdDesc(sessionId, pageable)
                .map(this::toResponse);
        return PageResponse.of(page);
    }

    @Override
    public List<AiChatSessionResponse> getSessions() {
        User currentUser = familySecurityUtil.getCurrentUser();
        return sessionRepository.findByUserIdAndStatusOrderByUpdatedAtDescIdDesc(currentUser.getId(), "ACTIVE")
                .stream()
                .map(session -> AiChatSessionResponse.builder()
                        .id(session.getId())
                        .title(session.getTitle())
                        .status(session.getStatus())
                        .createdAt(session.getCreatedAt())
                        .updatedAt(session.getUpdatedAt())
                        .build())
                .toList();
    }

    @Override
    @Transactional
    public void deleteSession(Long sessionId) {
        if (sessionId == null || sessionId <= 0) throw BadRequestException.internal("Mã phiên trò chuyện không hợp lệ");
        User currentUser = familySecurityUtil.getCurrentUser();
        AiChatSession session = sessionRepository.findByIdAndUserIdForUpdate(sessionId, currentUser.getId())
                .orElseThrow(() -> new ResourceNotFoundException("AiChatSession", sessionId));
        messageRepository.deleteBySessionId(sessionId);
        if (idempotencyRecordRepository != null) {
            idempotencyRecordRepository.deleteByConversationIdAndUserId(sessionId, currentUser.getId());
        }
        sessionRepository.delete(session);
        sessionRepository.flush();
    }

    private String sha256Hex(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder hexString = new StringBuilder();
            for (byte b : hash) {
                String hex = Integer.toHexString(0xff & b);
                if (hex.length() == 1) hexString.append('0');
                hexString.append(hex);
            }
            return hexString.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm not available", e);
        }
    }

    private String createTitle(String message) {
        if (message == null || message.isBlank()) {
            return "Cuộc trò chuyện AI";
        }
        String compact = message.trim().replaceAll("\\s+", " ");
        return compact.length() > 80 ? compact.substring(0, 80) : compact;
    }

    private AiChatMessageResponse toResponse(AiChatMessage message) {
        return AiChatMessageResponse.builder()
                .id(message.getId())
                .sessionId(message.getSession() != null ? message.getSession().getId() : null)
                .role(message.getRole())
                .content(message.getContent())
                .structured(deserializeStructured(message.getStructuredResponseJson()))
                .createdAt(message.getCreatedAt())
                .build();
    }

    private String serializeStructured(StructuredChatPayloadResponse structured) {
        if (structured == null) return null;
        try {
            return objectMapper.writeValueAsString(structured);
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize structured AI response", e);
        }
    }

    private StructuredChatPayloadResponse deserializeStructured(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return objectMapper.readValue(value, StructuredChatPayloadResponse.class);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to deserialize structured AI response", e);
        }
    }
}
