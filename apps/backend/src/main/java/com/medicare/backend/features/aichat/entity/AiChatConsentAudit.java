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
@Table(name = "ai_chat_consent_audit", indexes = {
        @Index(name = "idx_ai_chat_consent_audit_consent", columnList = "consent_id,event_at")
})
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiChatConsentAudit extends BaseEntity {

    @ManyToOne(optional = false)
    @JoinColumn(name = "consent_id", nullable = false)
    private AiChatConsent consent;

    @ManyToOne(optional = false)
    @JoinColumn(name = "actor_user_id", nullable = false)
    private User actor;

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
    private Set<AiChatDataCategory> dataCategories;

    @Column(name = "notice_version", nullable = false, length = 80)
    private String noticeVersion;

    @Column(name = "event_type", nullable = false, length = 20)
    private String eventType;

    @Column(name = "event_at", nullable = false)
    private Instant eventAt;

    @Column(name = "client_correlation_id", length = 80)
    private String clientCorrelationId;
}
