package com.medicare.backend.features.aichat.repository;

import com.medicare.backend.features.aichat.entity.AiChatIdempotencyRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface AiChatIdempotencyRecordRepository extends JpaRepository<AiChatIdempotencyRecord, Long> {
    Optional<AiChatIdempotencyRecord> findByUserIdAndKeyHash(Long userId, String keyHash);
}
