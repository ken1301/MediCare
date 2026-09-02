package com.medicare.backend.features.cabinet.repository;

import com.medicare.backend.features.cabinet.entity.CabinetMedicineIdempotencyRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

public interface CabinetMedicineIdempotencyRecordRepository
        extends JpaRepository<CabinetMedicineIdempotencyRecord, Long> {

    Optional<CabinetMedicineIdempotencyRecord> findByUserIdAndKeyHash(Long userId, String keyHash);

    @Modifying
    @Query(value = """
            INSERT INTO cabinet_medicine_idempotency_records
                (created_at, updated_at, version, user_id, cabinet_id, key_hash, request_hash, status, expires_at)
            VALUES (CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, :userId, :cabinetId, :keyHash, :requestHash, 'IN_PROGRESS', :expiresAt)
            ON CONFLICT (user_id, key_hash) DO NOTHING
            """, nativeQuery = true)
    int tryClaim(
            @Param("userId") Long userId,
            @Param("cabinetId") Long cabinetId,
            @Param("keyHash") String keyHash,
            @Param("requestHash") String requestHash,
            @Param("expiresAt") Instant expiresAt
    );

    @Modifying
    @Query("delete from CabinetMedicineIdempotencyRecord record where record.expiresAt <= :cutoff")
    int deleteExpired(@Param("cutoff") Instant cutoff);
}