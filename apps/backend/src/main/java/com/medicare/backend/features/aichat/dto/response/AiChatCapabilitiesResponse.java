package com.medicare.backend.features.aichat.dto.response;

import com.medicare.backend.features.aichat.enums.ChatMode;

import java.util.List;

public record AiChatCapabilitiesResponse(
        boolean featureEnabled,
        String noticeVersion,
        List<ChatMode> availableModes,
        String provider,
        String region,
        String retention,
        String privacyPolicyUrl) {
}
