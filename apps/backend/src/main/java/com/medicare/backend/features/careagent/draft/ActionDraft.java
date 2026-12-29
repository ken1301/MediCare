package com.medicare.backend.features.careagent.draft;

import com.medicare.backend.core.entity.BaseEntity;
import com.medicare.backend.features.careagent.check.PrescriptionCheckResult;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** An action waiting for its creator to confirm it. */
@Entity
@Table(name = "action_drafts", indexes = {
        @Index(name = "idx_action_drafts_creator", columnList = "creator_user_id,health_profile_id,status"),
        @Index(name = "idx_action_drafts_expiry", columnList = "expires_at")
})
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ActionDraft extends BaseEntity {

    @Column(name = "creator_user_id", nullable = false)
    private Long creatorUserId;

    @Column(name = "health_profile_id", nullable = false)
    private Long healthProfileId;

    @Column(name = "family_id")
    private Long familyId;

    @Enumerated(EnumType.STRING)
    @Column(name = "draft_type", nullable = false, length = 30)
    private ActionDraftType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ActionDraftStatus status;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private ActionDraftPayload payload;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "confirmed_check", columnDefinition = "jsonb")
    private PrescriptionCheckResult confirmedCheck;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "result_ids", nullable = false, columnDefinition = "jsonb")
    @Builder.Default
    private List<Long> resultIds = List.of();

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "confirmed_at")
    private Instant confirmedAt;

    @Column(name = "content_purged_at")
    private Instant contentPurgedAt;

    @Version
    @Column(nullable = false)
    @Builder.Default
    private Long version = 0L;

    /** The hourly job may not have run yet, so an overdue draft counts as expired already. */
    public ActionDraftStatus statusAt(Instant now) {
        return status == ActionDraftStatus.PENDING && !expiresAt.isAfter(now)
                ? ActionDraftStatus.EXPIRED
                : status;
    }
}
