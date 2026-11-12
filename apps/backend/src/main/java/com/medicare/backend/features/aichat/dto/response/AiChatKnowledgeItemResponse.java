package com.medicare.backend.features.aichat.dto.response;

import java.time.LocalDate;

public record AiChatKnowledgeItemResponse(
        String ref,
        String title,
        String kind,
        String url,
        LocalDate reviewedAt) {
}
