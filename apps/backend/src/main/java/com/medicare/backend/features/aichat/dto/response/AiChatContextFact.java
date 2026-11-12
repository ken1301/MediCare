package com.medicare.backend.features.aichat.dto.response;

import com.medicare.backend.features.aichat.enums.AiChatDataCategory;

import java.time.Instant;

public record AiChatContextFact(
        String ref,
        AiChatDataCategory category,
        String label,
        String value,
        Instant updatedAt) {
}
