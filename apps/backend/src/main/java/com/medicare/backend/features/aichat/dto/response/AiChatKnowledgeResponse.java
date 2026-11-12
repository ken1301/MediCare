package com.medicare.backend.features.aichat.dto.response;

import java.util.List;

public record AiChatKnowledgeResponse(
        String version,
        List<AiChatKnowledgeItemResponse> items) {
}
