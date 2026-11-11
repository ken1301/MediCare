package com.medicare.backend.features.aichat.dto.response;

import lombok.Builder;
import lombok.Value;

import java.time.Instant;

@Value
@Builder
public class AiChatConsentResponse {
    boolean granted;
    Long id;
    String purpose;
    String noticeVersion;
    Instant grantedAt;
    Instant expiresAt;
    Instant revokedAt;
    int historyRetentionDays;
    String providerName;
    String providerProcessingRegion;
    String providerRetentionNotice;
}
