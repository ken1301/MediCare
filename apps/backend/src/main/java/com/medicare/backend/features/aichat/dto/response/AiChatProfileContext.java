package com.medicare.backend.features.aichat.dto.response;

import java.time.Instant;
import java.util.List;

public record AiChatProfileContext(
        String profileRef,
        Instant asOf,
        List<AiChatContextFact> facts) {
}
