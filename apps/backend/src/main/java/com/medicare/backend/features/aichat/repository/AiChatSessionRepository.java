package com.medicare.backend.features.aichat.repository;

import com.medicare.backend.features.aichat.entity.AiChatSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import jakarta.persistence.LockModeType;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public interface AiChatSessionRepository extends JpaRepository<AiChatSession, Long> {
    Optional<AiChatSession> findByUserIdAndStatus(Long userId, String status);
    Optional<AiChatSession> findByIdAndUserId(Long id, Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select session from AiChatSession session where session.id = :id and session.user.id = :userId")
    Optional<AiChatSession> findByIdAndUserIdForUpdate(
            @Param("id") Long id, @Param("userId") Long userId);

    @Query(value = """
            select s.* from ai_chat_sessions s
            where s.updated_at < :cutoff
              and not exists (
                  select 1 from ai_chat_messages m
                  where m.session_id = s.id and m.created_at >= :cutoff
              )
              and not exists (
                  select 1 from ai_chat_idempotency_records r
                  where r.conversation_id = s.id and r.user_id = s.user_id
                    and r.status = 'IN_PROGRESS' and r.expires_at > :now
              )
            order by s.updated_at, s.id
            limit 100 for update of s skip locked
            """, nativeQuery = true)
    List<AiChatSession> lockExpiredHistoryBatch(@Param("cutoff") Instant cutoff, @Param("now") Instant now);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update AiChatSession session
            set session.status = 'REVOKED', session.contextEpoch = session.contextEpoch + 1
            where session.messageConsent.id = :consentId or session.profileConsent.id = :consentId
            """)
    int revokeSessionsBoundToConsent(@Param("consentId") Long consentId);
}
