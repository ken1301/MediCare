package com.medicare.backend.features.careagent.agent.run;

import com.medicare.backend.core.entity.BaseEntity;
import com.medicare.backend.features.aichat.entity.AiChatSession;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import org.hibernate.type.SqlTypes;

/** One turn of the care agent: its progress while running, then its outcome. */
@Entity
@Table(name = "agent_runs",
        indexes = @Index(name = "idx_agent_runs_session", columnList = "session_id,id"),
        uniqueConstraints = @UniqueConstraint(
                name = "uk_agent_runs_user_request_key", columnNames = {"user_id", "request_key_hash"}))
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AgentRun extends BaseEntity {

    /** Longer than any turn may take, so a run this old was cut off by a restart. */
    static final Duration STALE_AFTER = Duration.ofSeconds(60);

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "session_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private AiChatSession session;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "request_key_hash", nullable = false, length = 64)
    private String requestKeyHash;

    @Column(name = "request_hash", nullable = false, length = 64)
    private String requestHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AgentRunStatus status;

    /** THINKING, or the wire name of the tool that is running. */
    @Column(length = 40)
    private String stage;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    @Builder.Default
    private List<AgentRunStep> steps = List.of();

    /** Doctors named in this session so far, in order: the first one is "doctor_1". */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "doctor_ids", nullable = false, columnDefinition = "jsonb")
    @Builder.Default
    private List<Long> doctorIds = List.of();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private AgentRunResult result;

    @Column(name = "message_id")
    private Long messageId;

    @Column(name = "error_code", length = 40)
    private String errorCode;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt;

    @Column(name = "finished_at")
    private Instant finishedAt;

    @Version
    @Column(nullable = false)
    @Builder.Default
    private Long version = 0L;

    boolean isStale(Instant now) {
        return status == AgentRunStatus.RUNNING && startedAt.plus(STALE_AFTER).isBefore(now);
    }

    void finish(AgentRunStatus outcome, String code) {
        status = outcome;
        errorCode = code;
        stage = null;
        finishedAt = Instant.now();
    }
}
