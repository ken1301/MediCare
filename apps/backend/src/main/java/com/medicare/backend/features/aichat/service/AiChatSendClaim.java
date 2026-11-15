package com.medicare.backend.features.aichat.service;

import com.medicare.backend.features.aichat.dto.response.ChatV2Response;

public record AiChatSendClaim(
        Long conversationId,
        Long contextEpoch,
        boolean replay,
        ChatV2Response cachedResponse) {
}
