package com.medicare.backend.features.media.entity;

import com.medicare.backend.core.entity.BaseEntity;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.media.enums.MediaFileStatus;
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
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "media_files",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_media_files_relative_path", columnNames = "relative_path")
        },
        indexes = {
                @Index(name = "idx_media_files_status_created_at", columnList = "status, created_at"),
                @Index(name = "idx_media_files_owner_id", columnList = "owner_id")
        })
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MediaFile extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "owner_id", nullable = false)
    private User owner;

    @Column(nullable = false, length = 50)
    private String category;

    @Column(name = "relative_path", nullable = false, length = 1000, unique = true)
    private String relativePath;

    @Column(name = "content_type", nullable = false, length = 100)
    private String contentType;

    @Column(name = "size_bytes", nullable = false)
    private Long sizeBytes;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private MediaFileStatus status;

    @Column(name = "purge_reason", length = 500)
    private String purgeReason;

    @Column(name = "purge_requested_at")
    private Instant purgeRequestedAt;

    @Column(name = "purged_at")
    private Instant purgedAt;

    @Column(name = "cleanup_attempts", nullable = false)
    @Builder.Default
    private int cleanupAttempts = 0;

    @Column(name = "cleanup_last_attempt_at")
    private Instant cleanupLastAttemptAt;
}
