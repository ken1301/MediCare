package com.medicare.backend.features.aichat.dto.response;

import com.medicare.backend.features.aichat.enums.AiChatConsentPurpose;
import com.medicare.backend.features.aichat.enums.AiChatDataCategory;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Set;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiChatConsentResponse {
    private Long id;
    private AiChatConsentPurpose purpose;
    private Long profileId;
    private Set<AiChatDataCategory> dataCategories;
    private Instant grantedAt;
    private Instant expiresAt;
    private Instant revokedAt;
    private String noticeVersion;
}
