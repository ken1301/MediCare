package com.medicare.backend.features.medication.entity;

import com.medicare.backend.core.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(
        name = "medication_create_idempotency_records",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_medication_create_idempotency_scope_key",
                columnNames = {"user_id", "health_profile_id", "key_hash"}
        ),
        indexes = @Index(name = "idx_medication_create_idempotency_profile", columnList = "health_profile_id")
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MedicationCreateIdempotencyRecord extends BaseEntity {

    @Version
    @Column(nullable = false)
    @Builder.Default
    private Long version = 0L;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "health_profile_id", nullable = false)
    private Long healthProfileId;

    @Column(name = "key_hash", nullable = false, length = 64)
    private String keyHash;

    @Column(name = "request_hash", nullable = false, length = 64)
    private String requestHash;

    @Column(nullable = false, length = 20)
    private String status;

    @Column(name = "medication_id")
    private Long medicationId;
}
