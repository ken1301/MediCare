package com.medicare.backend.features.aichat.dto.response;

public record AiChatFeedbackResponse(Long messageId, String rating, String reason) {
}
