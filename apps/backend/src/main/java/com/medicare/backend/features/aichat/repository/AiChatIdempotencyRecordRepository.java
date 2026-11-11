package com.medicare.backend.features.aichat.repository;

import com.medicare.backend.features.aichat.entity.AiChatIdempotencyRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Optional;

@Repository
public interface AiChatIdempotencyRecordRepository extends JpaRepository<AiChatIdempotencyRecord, Long> {
    Optional<AiChatIdempotencyRecord> findByUserIdAndKeyHash(Long userId, String keyHash);

    @Modifying
    @Query("delete from AiChatIdempotencyRecord r where r.conversationId = :conversationId and r.user.id = :userId")
    int deleteByConversationIdAndUserId(@Param("conversationId") Long conversationId, @Param("userId") Long userId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from AiChatIdempotencyRecord record where record.expiresAt <= :cutoff")
    int deleteExpiredRecords(@Param("cutoff") Instant cutoff);
}
