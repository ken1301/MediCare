package com.medicare.backend.features.aichat.entity;

import com.medicare.backend.core.entity.BaseEntity;
import com.medicare.backend.features.auth.entity.User;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(name = "ai_chat_consents", uniqueConstraints = {
        @UniqueConstraint(name = "uk_ai_chat_consent_user_key", columnNames = {"user_id", "request_key_hash"})
}, indexes = {
        @Index(name = "idx_ai_chat_consent_active", columnList = "user_id,purpose,expires_at,revoked_at")
})
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiChatConsent extends BaseEntity {
    public static final String PURPOSE_MESSAGE_PROCESSING = "AI_CHAT_MESSAGE_PROCESSING";

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false, length = 40)
    private String purpose;

    @Column(name = "notice_version", nullable = false, length = 80)
    private String noticeVersion;

    @Column(name = "provider_policy_version", nullable = false, length = 80)
    private String providerPolicyVersion;

    @Column(name = "granted_at", nullable = false)
    private Instant grantedAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @Column(name = "request_key_hash", nullable = false, length = 64)
    private String requestKeyHash;

    @Column(name = "request_hash", nullable = false, length = 64)
    private String requestHash;
}
