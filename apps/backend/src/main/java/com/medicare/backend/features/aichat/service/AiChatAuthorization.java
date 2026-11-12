package com.medicare.backend.features.aichat.service;

import com.medicare.backend.features.aichat.entity.AiChatConsent;
import com.medicare.backend.features.aichat.enums.ChatMode;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;

public record AiChatAuthorization(
        ChatMode mode,
        Long familyId,
        HealthProfile profile,
        AiChatConsent messageConsent,
        AiChatConsent profileConsent) {
}
