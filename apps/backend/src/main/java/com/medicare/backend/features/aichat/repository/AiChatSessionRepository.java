package com.medicare.backend.features.aichat.repository;

import com.medicare.backend.features.aichat.entity.AiChatSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import jakarta.persistence.LockModeType;

import java.util.Optional;
import java.util.List;

@Repository
public interface AiChatSessionRepository extends JpaRepository<AiChatSession, Long> {
    Optional<AiChatSession> findByUserIdAndStatus(Long userId, String status);
    Optional<AiChatSession> findTopByUserIdAndStatusOrderByUpdatedAtDescIdDesc(Long userId, String status);
    Optional<AiChatSession> findByIdAndUserId(Long id, Long userId);
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select session from AiChatSession session where session.id = :id and session.user.id = :userId")
    Optional<AiChatSession> findByIdAndUserIdForShare(@Param("id") Long id, @Param("userId") Long userId);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select session from AiChatSession session where session.id = :id and session.user.id = :userId")
    Optional<AiChatSession> findByIdAndUserIdForUpdate(@Param("id") Long id, @Param("userId") Long userId);
    List<AiChatSession> findByUserIdAndStatusOrderByUpdatedAtDescIdDesc(Long userId, String status);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<AiChatSession> findTop100ByUpdatedAtBeforeOrderByUpdatedAtAsc(java.time.Instant cutoff);
}
