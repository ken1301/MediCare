package com.medicare.backend.features.media.repository;

import com.medicare.backend.features.media.entity.MediaFile;
import com.medicare.backend.features.media.enums.MediaFileStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public interface MediaFileRepository extends JpaRepository<MediaFile, Long> {

    Optional<MediaFile> findByRelativePath(String relativePath);

    List<MediaFile> findAllByOwnerId(Long ownerId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT m FROM MediaFile m WHERE m.relativePath = :relativePath")
    Optional<MediaFile> findByRelativePathForUpdate(@Param("relativePath") String relativePath);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT m FROM MediaFile m WHERE m.id = :id")
    Optional<MediaFile> findByIdForUpdate(@Param("id") Long id);

    @Query("SELECT m.id FROM MediaFile m " +
            "WHERE m.category = :category AND m.status = :status AND m.createdAt < :cutoff " +
            "AND m.cleanupAttempts < :maxAttempts " +
            "AND (m.cleanupLastAttemptAt IS NULL OR m.cleanupLastAttemptAt < :retryBefore) " +
            "ORDER BY m.createdAt ASC, m.id ASC")
    List<Long> findExpiredStagedIds(
            @Param("category") String category,
            @Param("status") MediaFileStatus status,
            @Param("cutoff") Instant cutoff,
            @Param("maxAttempts") int maxAttempts,
            @Param("retryBefore") Instant retryBefore,
            Pageable pageable
    );

    @Query("SELECT m.id FROM MediaFile m " +
            "WHERE m.status = :status " +
            "AND m.cleanupAttempts < :maxAttempts " +
            "AND (m.cleanupLastAttemptAt IS NULL OR m.cleanupLastAttemptAt < :retryBefore) " +
            "ORDER BY m.purgeRequestedAt ASC, m.id ASC")
    List<Long> findPendingDeleteIds(
            @Param("status") MediaFileStatus status,
            @Param("maxAttempts") int maxAttempts,
            @Param("retryBefore") Instant retryBefore,
            Pageable pageable
    );
}
