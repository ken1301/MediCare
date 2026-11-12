package com.medicare.backend.features.aichat.entity;

import com.medicare.backend.core.entity.BaseEntity;
import com.medicare.backend.features.aichat.enums.AiChatConsentPurpose;
import com.medicare.backend.features.aichat.enums.AiChatDataCategory;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.family.entity.Family;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Set;

@Entity
@Table(name = "ai_chat_consents", indexes = {
        @Index(name = "idx_ai_chat_consents_grantor_scope", columnList = "grantor_user_id,purpose,subject_profile_id,family_id,expires_at"),
        @Index(name = "idx_ai_chat_consents_profile_purpose", columnList = "subject_profile_id,purpose")
})
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiChatConsent extends BaseEntity {

    @ManyToOne(optional = false)
    @JoinColumn(name = "grantor_user_id", nullable = false)
    private User grantor;

    @ManyToOne
    @JoinColumn(name = "subject_profile_id")
    private HealthProfile subjectProfile;

    @ManyToOne
    @JoinColumn(name = "family_id")
    private Family family;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private AiChatConsentPurpose purpose;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "data_categories", nullable = false, columnDefinition = "jsonb")
    @Builder.Default
    private Set<AiChatDataCategory> dataCategories = Set.of();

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

    @Version
    @Column(nullable = false)
    @Builder.Default
    private Long version = 0L;
}
