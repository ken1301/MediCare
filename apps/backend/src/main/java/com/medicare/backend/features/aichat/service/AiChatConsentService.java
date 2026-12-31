package com.medicare.backend.features.aichat.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.core.exception.DuplicateResourceException;
import com.medicare.backend.core.exception.ResourceNotFoundException;
import com.medicare.backend.features.aichat.dto.request.AiChatConsentGrantRequest;
import com.medicare.backend.features.aichat.dto.response.AiChatConsentResponse;
import com.medicare.backend.features.aichat.entity.AiChatConsent;
import com.medicare.backend.features.aichat.entity.AiChatConsentAudit;
import com.medicare.backend.features.aichat.enums.AiChatConsentPurpose;
import com.medicare.backend.features.aichat.enums.AiChatDataCategory;
import com.medicare.backend.features.aichat.repository.AiChatConsentAuditRepository;
import com.medicare.backend.features.aichat.repository.AiChatConsentRepository;
import com.medicare.backend.features.aichat.repository.AiChatSessionRepository;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.family.context.FamilyRequestContext;
import com.medicare.backend.features.family.entity.Family;
import com.medicare.backend.features.family.util.FamilySecurityUtil;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class AiChatConsentService {

    private static final Duration GRANT_TTL = Duration.ofHours(24);
    private static final Set<AiChatDataCategory> PROFILE_CONTEXT_CATEGORIES = Set.of(
            AiChatDataCategory.BASIC_HEALTH,
            AiChatDataCategory.MEDICATION_SCHEDULE,
            AiChatDataCategory.VACCINATION_SCHEDULE,
            AiChatDataCategory.GROWTH_RECORD);
    private static final String LOCAL_PROVIDER_POLICY_VERSION = "local-demo-v2-disabled";

    @Value("${app.ai.chat.notice-version:ai-chat-notice.v1}")
    private String currentNoticeVersion = "ai-chat-notice.v1";

    private final FamilySecurityUtil familySecurityUtil;
    private final AiChatPolicyService policyService;
    private final AiChatConsentRepository consentRepository;
    private final AiChatConsentAuditRepository auditRepository;
    private final AiChatSessionRepository sessionRepository;
    private final ObjectMapper objectMapper;

    public AiChatConsentService(
            FamilySecurityUtil familySecurityUtil,
            AiChatPolicyService policyService,
            AiChatConsentRepository consentRepository,
            AiChatConsentAuditRepository auditRepository,
            AiChatSessionRepository sessionRepository,
            ObjectMapper objectMapper) {
        this.familySecurityUtil = familySecurityUtil;
        this.policyService = policyService;
        this.consentRepository = consentRepository;
        this.auditRepository = auditRepository;
        this.sessionRepository = sessionRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public AiChatConsentGrantResult grant(AiChatConsentGrantRequest request, String idempotencyKey) {
        User actor = requireUser();
        validateRequest(request);
        String normalizedKey = normalizeIdempotencyKey(idempotencyKey);
        String keyHash = sha256(normalizedKey);

        Long familyId;
        HealthProfile profile = null;
        if (request.getPurpose() != AiChatConsentPurpose.AI_CHAT_MESSAGE_PROCESSING) {
            familyId = policyService.authorizeProfileGrant(actor, request.getProfileId());
            profile = familySecurityUtil.checkCanReadHealthProfile(request.getProfileId());
        } else {
            // FamilyRequestContext is populated only after the family interceptor
            // validates the request header. GENERAL never queries family/profile data.
            familyId = FamilyRequestContext.getFamilyId();
        }
        String requestHash = requestHash(request, familyId);

        var prior = consentRepository.findByGrantorIdAndRequestKeyHash(actor.getId(), keyHash);
        if (prior.isPresent()) {
            AiChatConsent existing = prior.get();
            if (!requestHash.equals(existing.getRequestHash())) {
                throw new DuplicateResourceException("Idempotency key was already used for a different consent request");
            }
            return new AiChatConsentGrantResult(toResponse(existing), true);
        }

        Instant now = Instant.now();
        Family family = null;
        if (familyId != null) {
            family = new Family();
            family.setId(familyId);
        }
        Set<AiChatDataCategory> categories = request.getDataCategories() == null
                ? Set.of()
                : Set.copyOf(request.getDataCategories());
        AiChatConsent consent = consentRepository.saveAndFlush(AiChatConsent.builder()
                .grantor(actor)
                .subjectProfile(profile)
                .family(family)
                .purpose(request.getPurpose())
                .dataCategories(categories)
                .noticeVersion(request.getNoticeVersion().trim())
                .providerPolicyVersion(LOCAL_PROVIDER_POLICY_VERSION)
                .grantedAt(now)
                .expiresAt(now.plus(GRANT_TTL))
                .requestKeyHash(keyHash)
                .requestHash(requestHash)
                .version(0L)
                .build());
        auditRepository.save(audit(consent, actor, "GRANTED", now));
        return new AiChatConsentGrantResult(toResponse(consent), false);
    }

    @Transactional(readOnly = true)
    public List<AiChatConsentResponse> list(Long profileId) {
        User actor = requireUser();
        Long familyId = FamilyRequestContext.getFamilyId();
        List<AiChatConsent> grants = profileId == null
                ? consentRepository.findAllByGrantorIdAndFamilyIdOrderByGrantedAtDescIdDesc(
                        actor.getId(), familyId)
                : consentRepository.findAllByGrantorIdAndSubjectProfileIdAndFamilyIdOrderByGrantedAtDescIdDesc(
                        actor.getId(), profileId, familyId);
        return grants.stream().map(this::toResponse).toList();
    }

    @Transactional
    public void revoke(Long consentId) {
        User actor = requireUser();
        if (consentId == null || consentId <= 0) {
            throw new ResourceNotFoundException("AiChatConsent", consentId == null ? 0L : consentId);
        }
        AiChatConsent consent = consentRepository.findByIdAndGrantorIdForUpdate(consentId, actor.getId())
                .orElseThrow(() -> new ResourceNotFoundException("AiChatConsent", consentId));
        if (consent.getRevokedAt() != null) {
            return;
        }

        Instant now = Instant.now();
        consent.setRevokedAt(now);
        consentRepository.save(consent);
        sessionRepository.revokeSessionsBoundToConsent(consent.getId());
        auditRepository.save(audit(consent, actor, "REVOKED", now));
    }

    private AiChatConsentAudit audit(AiChatConsent consent, User actor, String eventType, Instant eventAt) {
        return AiChatConsentAudit.builder()
                .consent(consent)
                .actor(actor)
                .subjectProfile(consent.getSubjectProfile())
                .family(consent.getFamily())
                .purpose(consent.getPurpose())
                .dataCategories(consent.getDataCategories())
                .noticeVersion(consent.getNoticeVersion())
                .eventType(eventType)
                .eventAt(eventAt)
                .build();
    }

    private AiChatConsentResponse toResponse(AiChatConsent consent) {
        return AiChatConsentResponse.builder()
                .id(consent.getId())
                .purpose(consent.getPurpose())
                .profileId(consent.getSubjectProfile() == null ? null : consent.getSubjectProfile().getId())
                .dataCategories(consent.getDataCategories() == null ? Set.of() : consent.getDataCategories())
                .grantedAt(consent.getGrantedAt())
                .expiresAt(consent.getExpiresAt())
                .revokedAt(consent.getRevokedAt())
                .noticeVersion(consent.getNoticeVersion())
                .build();
    }

    private User requireUser() {
        User user = familySecurityUtil.getCurrentUser();
        if (user == null || user.getRole() != Role.USER) {
            throw new AccessDeniedException("AI chat consent is available to user accounts only");
        }
        return user;
    }

    private void validateRequest(AiChatConsentGrantRequest request) {
        if (request == null || request.getPurpose() == null || request.getNoticeVersion() == null
                || request.getNoticeVersion().isBlank() || !Boolean.TRUE.equals(request.getAcknowledged())) {
            throw new BadRequestException("Explicit consent acknowledgement is required");
        }
        if (!currentNoticeVersion.equals(request.getNoticeVersion().trim())) {
            throw new BadRequestException("The current AI chat notice must be acknowledged");
        }
        Set<AiChatDataCategory> categories = request.getDataCategories() == null
                ? Set.of()
                : request.getDataCategories();
        if (request.getPurpose() == AiChatConsentPurpose.AI_CHAT_MESSAGE_PROCESSING) {
            if (request.getProfileId() != null || !categories.isEmpty()) {
                throw new BadRequestException("Message processing consent cannot include a profile or data categories");
            }
        } else if (request.getProfileId() == null || request.getProfileId() <= 0 || categories.isEmpty()) {
            throw new BadRequestException("Profile consent requires a profile and at least one allowed category");
        } else if (request.getPurpose() == AiChatConsentPurpose.AI_CHAT_PROFILE_CONTEXT
                && !PROFILE_CONTEXT_CATEGORIES.containsAll(categories)) {
            throw new BadRequestException("Profile consent cannot include agent-only categories");
        }
    }

    private String normalizeIdempotencyKey(String key) {
        if (key == null || key.isBlank() || key.trim().length() > 128) {
            throw BadRequestException.internal("X-Idempotency-Key must be non-blank and at most 128 characters");
        }
        return key.trim();
    }

    private String requestHash(AiChatConsentGrantRequest request, Long familyId) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("purpose", request.getPurpose());
        payload.put("profileId", request.getProfileId());
        payload.put("familyId", familyId);
        List<String> categories = new ArrayList<>();
        if (request.getDataCategories() != null) {
            request.getDataCategories().stream()
                    .map(Enum::name)
                    .sorted(Comparator.naturalOrder())
                    .forEach(categories::add);
        }
        payload.put("dataCategories", categories);
        payload.put("noticeVersion", request.getNoticeVersion().trim());
        payload.put("acknowledged", request.getAcknowledged());
        try {
            return sha256(objectMapper.writeValueAsString(payload));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Could not canonicalize consent request", e);
        }
    }

    private String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder result = new StringBuilder(64);
            for (byte item : digest) {
                result.append(String.format("%02x", item));
            }
            return result.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is unavailable", e);
        }
    }
}
