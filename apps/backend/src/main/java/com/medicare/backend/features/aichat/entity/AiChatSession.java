package com.medicare.backend.features.aichat.entity;

import com.medicare.backend.core.entity.BaseEntity;
import com.medicare.backend.features.aichat.entity.AiChatConsent;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.family.entity.Family;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "ai_chat_sessions", indexes = {
        @Index(name = "idx_ai_chat_sessions_user", columnList = "user_id")
})
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiChatSession extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(length = 200)
    private String title;

    @Column(nullable = false, length = 20)
    @Builder.Default
    private String status = "ACTIVE";

    @Column(nullable = false, length = 12)
    @Builder.Default
    private String mode = "LEGACY";

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "subject_profile_id")
    private HealthProfile subjectProfile;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "family_id")
    private Family family;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "message_consent_id")
    private AiChatConsent messageConsent;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "profile_consent_id")
    private AiChatConsent profileConsent;

    @Column(name = "context_epoch", nullable = false)
    @Builder.Default
    private Long contextEpoch = 0L;

    @Column(name = "notice_version", length = 80)
    private String noticeVersion;

    /** The reviewed prescription an AGENT session may turn into a new draft. */
    @Column(name = "agent_prescription_draft_id")
    private Long agentPrescriptionDraftId;
}
