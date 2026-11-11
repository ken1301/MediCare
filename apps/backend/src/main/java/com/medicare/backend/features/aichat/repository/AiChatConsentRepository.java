package com.medicare.backend.features.aichat.repository;

import com.medicare.backend.features.aichat.entity.AiChatConsent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

import java.time.Instant;
import java.util.Optional;

public interface AiChatConsentRepository extends JpaRepository<AiChatConsent, Long> {
    Optional<AiChatConsent> findFirstByUserIdAndPurposeAndRevokedAtIsNullAndExpiresAtAfterOrderByGrantedAtDesc(
            Long userId, String purpose, Instant now);
    Optional<AiChatConsent> findByIdAndUserId(Long id, Long userId);
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select consent from AiChatConsent consent where consent.id = :id and consent.user.id = :userId")
    Optional<AiChatConsent> findByIdAndUserIdForShare(@Param("id") Long id, @Param("userId") Long userId);
    Optional<AiChatConsent> findByUserIdAndRequestKeyHash(Long userId, String requestKeyHash);
}
