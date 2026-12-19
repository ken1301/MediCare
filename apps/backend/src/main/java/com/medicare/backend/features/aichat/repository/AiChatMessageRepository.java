package com.medicare.backend.features.aichat.repository;

import com.medicare.backend.features.aichat.entity.AiChatMessage;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

@Repository
public interface AiChatMessageRepository extends JpaRepository<AiChatMessage, Long> {
    List<AiChatMessage> findBySessionIdOrderByCreatedAtAsc(Long sessionId);
    Page<AiChatMessage> findBySessionIdOrderByCreatedAtDescIdDesc(Long sessionId, Pageable pageable);

    /** The latest six turns of one session, newest first. */
    List<AiChatMessage> findTop12BySessionIdOrderByCreatedAtDescIdDesc(Long sessionId);

    boolean existsBySessionIdAndCreatedAtGreaterThanEqual(Long sessionId, Instant cutoff);

    @Modifying
    @Query("delete from AiChatMessage message where message.session.id = :sessionId")
    int deleteHistoryForSession(@Param("sessionId") Long sessionId);
}
