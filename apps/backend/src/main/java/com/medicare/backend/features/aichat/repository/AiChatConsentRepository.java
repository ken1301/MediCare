package com.medicare.backend.features.aichat.repository;

import com.medicare.backend.features.aichat.entity.AiChatConsent;
import com.medicare.backend.features.aichat.enums.AiChatConsentPurpose;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public interface AiChatConsentRepository extends JpaRepository<AiChatConsent, Long> {
    Optional<AiChatConsent> findByGrantorIdAndRequestKeyHash(Long grantorId, String requestKeyHash);

    Optional<AiChatConsent> findByIdAndGrantorId(Long id, Long grantorId);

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
