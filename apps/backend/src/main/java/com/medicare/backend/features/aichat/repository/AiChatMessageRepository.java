package com.medicare.backend.features.aichat.repository;

import com.medicare.backend.features.aichat.entity.AiChatMessage;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface AiChatMessageRepository extends JpaRepository<AiChatMessage, Long> {
    List<AiChatMessage> findBySessionIdOrderByCreatedAtAsc(Long sessionId);
    Page<AiChatMessage> findBySessionIdOrderByCreatedAtDescIdDesc(Long sessionId, Pageable pageable);
    List<AiChatMessage> findTop8BySessionIdOrderByCreatedAtDescIdDesc(Long sessionId);

    @Modifying
    @Query("delete from AiChatMessage m where m.session.id = :sessionId")
    int deleteBySessionId(@Param("sessionId") Long sessionId);
}
