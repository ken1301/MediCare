package com.medicare.backend.features.medication.repository;

import com.medicare.backend.features.medication.entity.MedicationCreateIdempotencyRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface MedicationCreateIdempotencyRecordRepository
        extends JpaRepository<MedicationCreateIdempotencyRecord, Long> {

    Optional<MedicationCreateIdempotencyRecord> findByUserIdAndHealthProfileIdAndKeyHash(
            Long userId,
            Long healthProfileId,
            String keyHash
    );

    @Modifying
    @Query(value = """
            INSERT INTO medication_create_idempotency_records
                (created_at, updated_at, version, user_id, health_profile_id, key_hash, request_hash, status)
            VALUES (CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, :userId, :profileId, :keyHash, :requestHash, 'IN_PROGRESS')
            ON CONFLICT (user_id, health_profile_id, key_hash) DO NOTHING
            """, nativeQuery = true)
    int tryClaim(
            @Param("userId") Long userId,
            @Param("profileId") Long profileId,
            @Param("keyHash") String keyHash,
            @Param("requestHash") String requestHash
    );
}
