package com.medicare.backend.features.aichat.repository;

import com.medicare.backend.features.aichat.entity.AiChatConsentAudit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface AiChatConsentAuditRepository extends JpaRepository<AiChatConsentAudit, Long> {
}
