package com.medicare.backend.features.aichat.repository;

import com.medicare.backend.features.aichat.entity.AiChatConsent;
import com.medicare.backend.features.aichat.enums.AiChatConsentPurpose;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import jakarta.persistence.LockModeType;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public interface AiChatConsentRepository extends JpaRepository<AiChatConsent, Long> {
    Optional<AiChatConsent> findByGrantorIdAndRequestKeyHash(Long grantorId, String requestKeyHash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select consent from AiChatConsent consent where consent.id = :id and consent.grantor.id = :grantorId")
    Optional<AiChatConsent> findByIdAndGrantorIdForUpdate(
            @Param("id") Long id, @Param("grantorId") Long grantorId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select consent from AiChatConsent consent where consent.id = :id")
    Optional<AiChatConsent> findByIdForUpdate(@Param("id") Long id);

    List<AiChatConsent> findAllByGrantorIdAndFamilyIdOrderByGrantedAtDescIdDesc(
            Long grantorId, Long familyId);

    List<AiChatConsent> findAllByGrantorIdAndSubjectProfileIdAndFamilyIdOrderByGrantedAtDescIdDesc(
            Long grantorId, Long subjectProfileId, Long familyId);

    Optional<AiChatConsent> findFirstByGrantorIdAndPurposeAndSubjectProfileIdAndFamilyIdAndNoticeVersionAndRevokedAtIsNullAndExpiresAtAfterOrderByGrantedAtDesc(
            Long grantorId,
            AiChatConsentPurpose purpose,
            Long subjectProfileId,
            Long familyId,
            String noticeVersion,
            Instant now);
}
