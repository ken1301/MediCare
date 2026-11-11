package com.medicare.backend.features.aichat.service;

import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.core.exception.DuplicateResourceException;
import com.medicare.backend.core.exception.ResourceNotFoundException;
import com.medicare.backend.features.aichat.dto.request.CreateAiChatConsentRequest;
import com.medicare.backend.features.aichat.dto.response.AiChatConsentResponse;
import com.medicare.backend.features.aichat.entity.AiChatConsent;
import com.medicare.backend.features.aichat.repository.AiChatConsentRepository;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.family.util.FamilySecurityUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.function.Supplier;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class AiChatConsentService {
    private static final Duration CONSENT_LIFETIME = Duration.ofHours(24);
    private static final String OPERATION = "POST:/chat/consents";

    private final AiChatConsentRepository repository;
    private final FamilySecurityUtil familySecurityUtil;

    @Value("${app.ai.chat-notice-version:ai-chat-notice.v2}")
    private String currentNoticeVersion;

    @Value("${app.ai.provider-policy-version:local-synthetic.v1}")
    private String providerPolicyVersion;

    @Value("${app.ai.chat-history-retention-days:30}")
    private int historyRetentionDays;

    @Value("${app.ai.provider-display-name:OpenAI API}")
    private String providerDisplayName;

    @Value("${app.ai.provider-processing-region:Chưa công bố}")
    private String providerProcessingRegion;

    @Value("${app.ai.provider-retention-notice:Chưa xác nhận theo cấu hình nhà cung cấp}")
    private String providerRetentionNotice;

    @Transactional(readOnly = true)
    public AiChatConsentResponse status() {
        User user = familySecurityUtil.getCurrentUser();
        return repository.findFirstByUserIdAndPurposeAndRevokedAtIsNullAndExpiresAtAfterOrderByGrantedAtDesc(
                        user.getId(), AiChatConsent.PURPOSE_MESSAGE_PROCESSING, Instant.now())
                .map(this::toResponse)
                .orElseGet(() -> AiChatConsentResponse.builder()
                        .granted(false)
                        .purpose(AiChatConsent.PURPOSE_MESSAGE_PROCESSING)
                        .noticeVersion(currentNoticeVersion)
                        .historyRetentionDays(historyRetentionDays)
                        .providerName(providerDisplayName)
                        .providerProcessingRegion(providerProcessingRegion)
                        .providerRetentionNotice(providerRetentionNotice)
                        .build());
    }

    @Transactional
    public AiChatConsentResponse grant(CreateAiChatConsentRequest request, String idempotencyKey) {
        if (request == null || !Boolean.TRUE.equals(request.getAcknowledged())) {
            throw BadRequestException.internal("AI Chat consent acknowledgement is required");
        }
        if (!currentNoticeVersion.equals(request.getNoticeVersion())) {
            throw new BadRequestException("Thông tin đồng ý đã thay đổi. Vui lòng đọc lại trước khi tiếp tục.");
        }
        String key = normalizeKey(idempotencyKey);
        User user = familySecurityUtil.getCurrentUser();
        String keyHash = sha256(OPERATION + ":" + key);
        String effectivePolicyVersion = effectivePolicyVersion();
        String requestHash = sha256(AiChatConsent.PURPOSE_MESSAGE_PROCESSING + ":" + currentNoticeVersion + ":" + effectivePolicyVersion);
        Optional<AiChatConsent> existing = repository.findByUserIdAndRequestKeyHash(user.getId(), keyHash);
        if (existing.isPresent()) {
            if (!requestHash.equals(existing.get().getRequestHash())) {
                throw new DuplicateResourceException("IDEMPOTENCY_KEY_REUSED");
            }
            return toResponse(existing.get());
        }

        Instant now = Instant.now();
        AiChatConsent consent = AiChatConsent.builder()
                .user(user)
                .purpose(AiChatConsent.PURPOSE_MESSAGE_PROCESSING)
                .noticeVersion(currentNoticeVersion)
                .providerPolicyVersion(effectivePolicyVersion)
                .grantedAt(now)
                .expiresAt(now.plus(CONSENT_LIFETIME))
                .requestKeyHash(keyHash)
                .requestHash(requestHash)
                .build();
        try {
            return toResponse(repository.saveAndFlush(consent));
        } catch (DataIntegrityViolationException race) {
            AiChatConsent raced = repository.findByUserIdAndRequestKeyHash(user.getId(), keyHash)
                    .orElseThrow(() -> race);
            if (!requestHash.equals(raced.getRequestHash())) {
                throw new DuplicateResourceException("IDEMPOTENCY_KEY_REUSED");
            }
            return toResponse(raced);
        }
    }

    @Transactional
    public void revoke(Long consentId) {
        User user = familySecurityUtil.getCurrentUser();
        AiChatConsent consent = repository.findByIdAndUserId(consentId, user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("AiChatConsent", consentId));
        if (consent.getRevokedAt() == null) consent.setRevokedAt(Instant.now());
    }

    @Transactional(readOnly = true)
    public AiChatConsent requireCurrentGrant(Long userId) {
        String effectivePolicyVersion = effectivePolicyVersion();
        return repository.findFirstByUserIdAndPurposeAndRevokedAtIsNullAndExpiresAtAfterOrderByGrantedAtDesc(
                        userId, AiChatConsent.PURPOSE_MESSAGE_PROCESSING, Instant.now())
                .filter(consent -> currentNoticeVersion.equals(consent.getNoticeVersion())
                        && effectivePolicyVersion.equals(consent.getProviderPolicyVersion()))
                .orElseThrow(() -> new BadRequestException("Cần đồng ý xử lý nội dung chat bằng AI trước khi gửi."));
    }

    @Transactional
    public <T> T finalizeWithCurrentGrant(Long consentId, Long userId, Supplier<T> finalizeAction) {
        repository.findByIdAndUserIdForShare(consentId, userId)
                .filter(this::isCurrentGrant)
                .orElseThrow(() -> new BadRequestException("Consent đã bị thu hồi hoặc hết hạn; không lưu phản hồi AI."));
        return finalizeAction.get();
    }

    private AiChatConsentResponse toResponse(AiChatConsent consent) {
        boolean active = isCurrentGrant(consent);
        return AiChatConsentResponse.builder()
                .granted(active)
                .id(consent.getId())
                .purpose(consent.getPurpose())
                .noticeVersion(consent.getNoticeVersion())
                .grantedAt(consent.getGrantedAt())
                .expiresAt(consent.getExpiresAt())
                .revokedAt(consent.getRevokedAt())
                .historyRetentionDays(historyRetentionDays)
                .providerName(providerDisplayName)
                .providerProcessingRegion(providerProcessingRegion)
                .providerRetentionNotice(providerRetentionNotice)
                .build();
    }

    private boolean isCurrentGrant(AiChatConsent consent) {
        return consent.getRevokedAt() == null && consent.getExpiresAt().isAfter(Instant.now())
                && currentNoticeVersion.equals(consent.getNoticeVersion())
                && effectivePolicyVersion().equals(consent.getProviderPolicyVersion());
    }

    private String effectivePolicyVersion() {
        return sha256(providerPolicyVersion + "|history-retention-days=" + historyRetentionDays
                + "|provider=" + providerDisplayName
                + "|region=" + providerProcessingRegion
                + "|provider-retention=" + providerRetentionNotice);
    }

    private String normalizeKey(String value) {
        if (value == null || value.isBlank() || value.trim().length() > 128) {
            throw new BadRequestException("X-Idempotency-Key là bắt buộc và tối đa 128 ký tự.");
        }
        return value.trim();
    }

    private String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }
}
