package com.medicare.backend.features.aichat.repository;

import com.medicare.backend.features.aichat.entity.AiChatSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface AiChatSessionRepository extends JpaRepository<AiChatSession, Long> {
    Optional<AiChatSession> findByUserIdAndStatus(Long userId, String status);
    Optional<AiChatSession> findByIdAndUserId(Long id, Long userId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update AiChatSession session
            set session.status = 'REVOKED', session.contextEpoch = session.contextEpoch + 1
            where session.messageConsent.id = :consentId or session.profileConsent.id = :consentId
            """)
    int revokeSessionsBoundToConsent(@Param("consentId") Long consentId);
}
