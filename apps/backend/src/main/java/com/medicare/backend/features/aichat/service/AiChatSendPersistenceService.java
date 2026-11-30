package com.medicare.backend.features.aichat.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.medicare.backend.core.exception.DuplicateResourceException;
import com.medicare.backend.core.exception.ResourceNotFoundException;
import com.medicare.backend.core.exception.UpstreamServiceException;
import com.medicare.backend.features.aichat.dto.request.ChatRequest;
import com.medicare.backend.features.aichat.dto.response.ChatV2Response;
import com.medicare.backend.features.aichat.entity.AiChatConsent;
import com.medicare.backend.features.aichat.entity.AiChatIdempotencyRecord;
import com.medicare.backend.features.aichat.entity.AiChatMessage;
import com.medicare.backend.features.aichat.entity.AiChatSession;
import com.medicare.backend.features.aichat.enums.ChatMode;
import com.medicare.backend.features.aichat.exception.AiChatContextMismatchException;
import com.medicare.backend.features.aichat.repository.AiChatConsentRepository;
import com.medicare.backend.features.aichat.repository.AiChatIdempotencyRecordRepository;
import com.medicare.backend.features.aichat.repository.AiChatMessageRepository;
import com.medicare.backend.features.aichat.repository.AiChatSessionRepository;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.family.entity.Family;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/** Short database transactions for send claims and final persistence. */
@Service
public class AiChatSendPersistenceService {

    private static final Duration IDEMPOTENCY_TTL = Duration.ofHours(24);

    private final AiChatIdempotencyRecordRepository idempotencyRepository;
    private final AiChatSessionRepository sessionRepository;
    private final AiChatMessageRepository messageRepository;
    private final AiChatConsentRepository consentRepository;
    private final AiChatPolicyService policyService;
    private final ObjectMapper objectMapper;

    @PersistenceContext
    private EntityManager entityManager;

    public AiChatSendPersistenceService(
            AiChatIdempotencyRecordRepository idempotencyRepository,
            AiChatSessionRepository sessionRepository,
            AiChatMessageRepository messageRepository,
            AiChatConsentRepository consentRepository,
            AiChatPolicyService policyService,
            ObjectMapper objectMapper) {
        this.idempotencyRepository = idempotencyRepository;
        this.sessionRepository = sessionRepository;
        this.messageRepository = messageRepository;
        this.consentRepository = consentRepository;
        this.policyService = policyService;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public AiChatSendClaim claimAndOpen(
            User user,
            ChatRequest request,
            AiChatAuthorization expectedAuthorization,
            String keyHash,
            String requestHash) {
        Instant now = Instant.now();
        // Retention takes the session lock before removing its idempotency records.
        AiChatSession existingSession = request.getConversationId() == null ? null
                : sessionRepository.findByIdAndUserIdForUpdate(request.getConversationId(), user.getId())
                        .orElseThrow(() -> new ResourceNotFoundException("AiChatSession", request.getConversationId()));
        idempotencyRepository.deleteExpiredForKey(user.getId(), keyHash, now);
        int insertedClaim = idempotencyRepository.tryCreateInProgress(
                user.getId(), keyHash, requestHash, now.plus(IDEMPOTENCY_TTL));

        AiChatIdempotencyRecord record = idempotencyRepository.findByUserIdAndKeyHash(user.getId(), keyHash)
                .orElseThrow(() -> new IllegalStateException("Could not claim AI chat idempotency key"));
        if (!requestHash.equals(record.getRequestHash())) {
            throw new DuplicateResourceException("Idempotency key was used for a different chat request");
        }
        if ("COMPLETED".equals(record.getStatus())) {
            if (insertedClaim != 0 || record.getResponseJson() == null || record.getConversationId() == null) {
                throw new UpstreamServiceException("Stored AI chat response is unavailable.");
            }
            return new AiChatSendClaim(
                    record.getConversationId(), null, true, parseCachedResponse(record.getResponseJson()));
        }
        if (insertedClaim != 1 || !"IN_PROGRESS".equals(record.getStatus())) {
            throw new DuplicateResourceException("AI chat request is already in progress");
        }

        AiChatAuthorization current = policyService.authorizeRequest(user, request.getMode(), request.getProfileId());
        requireSameConsentBindings(expectedAuthorization, current);
        AiChatSession session;
        if (existingSession != null) {
            session = existingSession;
            AiChatAuthorization sessionAuthorization = policyService.authorizeSession(user, session);
            requireScopeMatches(request, session, current, sessionAuthorization);
        } else {
            session = sessionRepository.saveAndFlush(newSession(user, current));
        }

        record.setConversationId(session.getId());
        idempotencyRepository.save(record);
        return new AiChatSendClaim(session.getId(), session.getContextEpoch(), false, null);
    }

    /** Consent locks are acquired before the session lock, matching revocation's consent-then-session order. */
    @Transactional
    public ChatV2Response persistCompletedSend(
            User user,
            Long sessionId,
            Long expectedContextEpoch,
            String keyHash,
            String requestHash,
            String userMessage,
            ChatV2Response response) {
        AiChatSession observed = sessionRepository.findByIdAndUserId(sessionId, user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("AiChatSession", sessionId));
        Long messageConsentId = idOf(observed.getMessageConsent());
        Long profileConsentId = idOf(observed.getProfileConsent());
        if (messageConsentId != null) {
            AiChatConsent lockedConsent = consentRepository.findByIdForUpdate(messageConsentId)
                    .orElseThrow(AiChatContextMismatchException::new);
            entityManager.refresh(lockedConsent, LockModeType.PESSIMISTIC_WRITE);
        }
        if (profileConsentId != null) {
            AiChatConsent lockedConsent = consentRepository.findByIdForUpdate(profileConsentId)
                    .orElseThrow(AiChatContextMismatchException::new);
            entityManager.refresh(lockedConsent, LockModeType.PESSIMISTIC_WRITE);
        }

        AiChatSession session = sessionRepository.findByIdAndUserIdForUpdate(sessionId, user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("AiChatSession", sessionId));
        entityManager.refresh(session, LockModeType.PESSIMISTIC_WRITE);
        if (!Objects.equals(messageConsentId, idOf(session.getMessageConsent()))
                || !Objects.equals(profileConsentId, idOf(session.getProfileConsent()))
                || !Objects.equals(expectedContextEpoch, session.getContextEpoch())) {
            throw new AiChatContextMismatchException();
        }
        policyService.authorizeSession(user, session);

        messageRepository.saveAndFlush(AiChatMessage.builder()
                .session(session)
                .role("USER")
                .content(userMessage)
                .build());
        AiChatMessage assistantMessage = messageRepository.saveAndFlush(AiChatMessage.builder()
                .session(session)
                .role("ASSISTANT")
                .content(response.getReply())
                .build());
        response.setConversationId(sessionId);
        response.setMessageId(assistantMessage.getId());

        AiChatIdempotencyRecord record = idempotencyRepository
                .findByUserIdAndKeyHashForUpdate(user.getId(), keyHash)
                .orElseThrow(() -> new DuplicateResourceException("AI chat request claim expired"));
        if (!requestHash.equals(record.getRequestHash())
                || !"IN_PROGRESS".equals(record.getStatus())
                || !Objects.equals(sessionId, record.getConversationId())) {
            throw new DuplicateResourceException("AI chat request is already in progress");
        }
        try {
            record.setResponseJson(objectMapper.writeValueAsString(response));
        } catch (JsonProcessingException exception) {
            throw new UpstreamServiceException("Could not safely persist the AI chat response.", exception);
        }
        record.setStatus("COMPLETED");
        record.setExpiresAt(Instant.now().plus(IDEMPOTENCY_TTL));
        idempotencyRepository.save(record);
        return response;
    }

    @Transactional
    public void releaseBeforeOutbound(Long userId, String keyHash, String requestHash) {
        idempotencyRepository.releaseInProgress(userId, keyHash, requestHash);
    }

    private AiChatSession newSession(User user, AiChatAuthorization authorization) {
        Family family = null;
        if (authorization.familyId() != null) {
            family = new Family();
            family.setId(authorization.familyId());
        }
        return AiChatSession.builder()
                .user(user)
                .status("ACTIVE")
                .mode(authorization.mode().name())
                .subjectProfile(authorization.profile())
                .family(family)
                .messageConsent(authorization.messageConsent())
                .profileConsent(authorization.profileConsent())
                .contextEpoch(0L)
                .noticeVersion(authorization.messageConsent().getNoticeVersion())
                .build();
    }

    private void requireSameConsentBindings(AiChatAuthorization expected, AiChatAuthorization current) {
        if (!Objects.equals(idOf(expected.messageConsent()), idOf(current.messageConsent()))
                || !Objects.equals(idOf(expected.profileConsent()), idOf(current.profileConsent()))
                || !Objects.equals(expected.familyId(), current.familyId())) {
            throw new AiChatContextMismatchException();
        }
    }

    private void requireScopeMatches(
            ChatRequest request,
            AiChatSession session,
            AiChatAuthorization current,
            AiChatAuthorization sessionAuthorization) {
        Long sessionProfileId = session.getSubjectProfile() == null ? null : session.getSubjectProfile().getId();
        Long requestedProfileId = request.getMode() == ChatMode.PROFILE ? request.getProfileId() : null;
        if (!Objects.equals(session.getMode(), request.getMode().name())
                || !Objects.equals(sessionProfileId, requestedProfileId)
                || !Objects.equals(current.familyId(), sessionAuthorization.familyId())
                || !Objects.equals(idOf(current.messageConsent()), idOf(sessionAuthorization.messageConsent()))
                || !Objects.equals(idOf(current.profileConsent()), idOf(sessionAuthorization.profileConsent()))) {
            throw new AiChatContextMismatchException();
        }
    }

    private ChatV2Response parseCachedResponse(String json) {
        try {
            return objectMapper.readerFor(ChatV2Response.class)
                    .with(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                    .readValue(json);
        } catch (Exception exception) {
            throw new UpstreamServiceException("Stored AI chat response is unavailable.", exception);
        }
    }

    private Long idOf(AiChatConsent consent) {
        return consent == null ? null : consent.getId();
    }
}
