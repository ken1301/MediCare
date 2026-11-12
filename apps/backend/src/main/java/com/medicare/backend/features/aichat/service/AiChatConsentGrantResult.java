package com.medicare.backend.features.aichat.service;

import com.medicare.backend.features.aichat.dto.response.AiChatConsentResponse;

public record AiChatConsentGrantResult(AiChatConsentResponse consent, boolean replayed) {
}
