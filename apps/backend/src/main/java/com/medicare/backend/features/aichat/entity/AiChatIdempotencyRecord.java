package com.medicare.backend.features.aichat.entity;

import com.medicare.backend.core.entity.BaseEntity;
import com.medicare.backend.features.auth.entity.User;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(
        name = "ai_chat_idempotency_records",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_ai_chat_idempotency_user_key", columnNames = {"user_id", "key_hash"})
        },
        indexes = {
                @Index(name = "idx_ai_chat_idempotency_user", columnList = "user_id"),
                @Index(name = "idx_ai_chat_idempotency_expires_at", columnList = "expires_at")
        }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiChatIdempotencyRecord extends BaseEntity {

    @Version
    @Column(nullable = false)
    @Builder.Default
    private Long version = 0L;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "key_hash", nullable = false, length = 64)
    private String keyHash;

    @Column(name = "request_hash", nullable = false, length = 64)
    private String requestHash;

    @Column(nullable = false, length = 20)
    private String status;

    @Column(name = "response_json", columnDefinition = "TEXT")
    private String responseJson;

    @Column(name = "conversation_id")
    private Long conversationId;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;
}
