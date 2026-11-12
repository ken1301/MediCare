package com.medicare.backend.features.aichat.service.impl;

import com.medicare.backend.core.api.PageResponse;
import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.core.exception.ResourceNotFoundException;
import com.medicare.backend.core.exception.UpstreamServiceException;
import com.medicare.backend.features.aichat.dto.request.ChatRequest;
import com.medicare.backend.features.aichat.dto.response.AiChatMessageResponse;
import com.medicare.backend.features.aichat.dto.response.ChatResponse;
import com.medicare.backend.features.aichat.entity.AiChatSession;
import com.medicare.backend.features.aichat.enums.ChatMode;
import com.medicare.backend.features.aichat.exception.AiChatContextMismatchException;
import com.medicare.backend.features.aichat.repository.AiChatMessageRepository;
import com.medicare.backend.features.aichat.repository.AiChatSessionRepository;
import com.medicare.backend.features.aichat.service.AiChatAuthorization;
import com.medicare.backend.features.aichat.service.AiChatPolicyService;
import com.medicare.backend.features.aichat.service.AiChatService;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.family.util.FamilySecurityUtil;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;

@Service
@Transactional(readOnly = true)
public class ProviderAiChatServiceImpl implements AiChatService {

    private static final int MAX_MESSAGE_LENGTH = 4000;

    private final FamilySecurityUtil familySecurityUtil;
    private final AiChatSessionRepository sessionRepository;
    private final AiChatMessageRepository messageRepository;
    private final AiChatPolicyService policyService;

    public ProviderAiChatServiceImpl(
            FamilySecurityUtil familySecurityUtil,
            AiChatSessionRepository sessionRepository,
            AiChatMessageRepository messageRepository,
            AiChatPolicyService policyService) {
        this.familySecurityUtil = familySecurityUtil;
        this.sessionRepository = sessionRepository;
        this.messageRepository = messageRepository;
        this.policyService = policyService;
    }

    @Override
    public ChatResponse sendMessage(ChatRequest request) {
        return sendMessage(request, null);
    }

    @Override
    public ChatResponse sendMessage(ChatRequest request, String idempotencyKey) {
        validateRequest(request, idempotencyKey);

        User currentUser = familySecurityUtil.getCurrentUser();
        AiChatAuthorization requestedAuthorization = policyService.authorizeRequest(
                currentUser, request.getMode(), request.getProfileId());

        if (request.getConversationId() != null) {
            AiChatSession session = sessionRepository
                    .findByIdAndUserId(request.getConversationId(), currentUser.getId())
                    .orElseThrow(() -> new ResourceNotFoundException("AiChatSession", request.getConversationId()));
            AiChatAuthorization sessionAuthorization = policyService.authorizeSession(currentUser, session);
            validateSessionBinding(request, session, requestedAuthorization, sessionAuthorization);
        }

        // The Python endpoint currently implements chat.v1. Never forward a V2
        // request, consent, message, or profile context to that incompatible API.
        throw new UpstreamServiceException("AI chat is unavailable until the AI service supports chat.v2.");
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

    private void validateRequest(ChatRequest request, String idempotencyKey) {
        if (request == null) {
            throw BadRequestException.internal("Chat request is required");
        }
        if (request.getMessage() == null || request.getMessage().isBlank()) {
            throw BadRequestException.internal("Nội dung chat không được để trống");
        }
        if (request.getMessage().length() > MAX_MESSAGE_LENGTH) {
            throw BadRequestException.internal("Nội dung chat không được vượt quá " + MAX_MESSAGE_LENGTH + " ký tự");
        }
        if (idempotencyKey != null
                && (idempotencyKey.isBlank() || idempotencyKey.trim().length() > 128)) {
            throw BadRequestException.internal("X-Idempotency-Key must be non-blank and at most 128 characters");
        }
        ChatMode mode = request.getMode();
        Long profileId = request.getProfileId();
        if (mode == null
                || (mode == ChatMode.GENERAL && profileId != null)
                || (mode == ChatMode.PROFILE && (profileId == null || profileId <= 0))) {
            throw BadRequestException.internal("Chat mode and profile scope do not match");
        }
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
                || !Objects.equals(requestAuthorization.familyId(), sessionAuthorization.familyId())) {
            throw new AiChatContextMismatchException();
        }
    }

    private AiChatMessageResponse toResponse(com.medicare.backend.features.aichat.entity.AiChatMessage message) {
        return AiChatMessageResponse.builder()
                .id(message.getId())
                .sessionId(message.getSession() == null ? null : message.getSession().getId())
                .role(message.getRole())
                .content(message.getContent())
                .createdAt(message.getCreatedAt())
                .build();
    }
}
