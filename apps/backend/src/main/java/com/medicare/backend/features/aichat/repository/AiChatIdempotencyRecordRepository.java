package com.medicare.backend.features.aichat.repository;

import com.medicare.backend.features.aichat.entity.AiChatIdempotencyRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import jakarta.persistence.LockModeType;

import java.time.Instant;
import java.util.Optional;

@Repository
public interface AiChatIdempotencyRecordRepository extends JpaRepository<AiChatIdempotencyRecord, Long> {
    Optional<AiChatIdempotencyRecord> findByUserIdAndKeyHash(Long userId, String keyHash);

    boolean existsByConversationIdAndUserIdAndStatusAndExpiresAtAfter(
            Long conversationId, Long userId, String status, Instant now);

    @Modifying
    @Query("""
            delete from AiChatIdempotencyRecord record
            where record.conversationId = :sessionId and record.user.id = :userId
            """)
    int deleteHistoryForSession(@Param("sessionId") Long sessionId, @Param("userId") Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select record from AiChatIdempotencyRecord record where record.user.id = :userId and record.keyHash = :keyHash")
    Optional<AiChatIdempotencyRecord> findByUserIdAndKeyHashForUpdate(
            @Param("userId") Long userId, @Param("keyHash") String keyHash);

    @Modifying
    @Query(value = """
            insert into ai_chat_idempotency_records
                (created_at, updated_at, version, user_id, key_hash, request_hash, status, expires_at)
            values
                (CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, :userId, :keyHash, :requestHash, 'IN_PROGRESS', :expiresAt)
            on conflict (user_id, key_hash) do nothing
            """, nativeQuery = true)
    int tryCreateInProgress(
            @Param("userId") Long userId,
            @Param("keyHash") String keyHash,
            @Param("requestHash") String requestHash,
            @Param("expiresAt") Instant expiresAt);

    @Modifying
    @Query(value = "delete from ai_chat_idempotency_records " +
            "where user_id = :userId and key_hash = :keyHash and expires_at <= :now", nativeQuery = true)
    int deleteExpiredForKey(
            @Param("userId") Long userId,
            @Param("keyHash") String keyHash,
            @Param("now") Instant now);

    @Modifying
    @Query(value = "delete from ai_chat_idempotency_records " +
            "where user_id = :userId and key_hash = :keyHash and request_hash = :requestHash " +
            "and status = 'IN_PROGRESS'", nativeQuery = true)
    int releaseInProgress(
            @Param("userId") Long userId,
            @Param("keyHash") String keyHash,
            @Param("requestHash") String requestHash);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from AiChatIdempotencyRecord record where record.expiresAt <= :cutoff")
    int deleteExpiredRecords(@Param("cutoff") Instant cutoff);
}
