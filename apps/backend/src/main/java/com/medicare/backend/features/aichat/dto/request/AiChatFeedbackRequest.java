package com.medicare.backend.features.aichat.dto.request;

import jakarta.validation.constraints.NotNull;

/** Body of POST /chat/messages/{messageId}/feedback. The reason is kept only for DOWN. */
public record AiChatFeedbackRequest(@NotNull Rating rating, Reason reason) {

    public enum Rating {
        UP,
        DOWN
    }

    public enum Reason {
        WRONG_INFO,
        NOT_RELEVANT,
        HARD_TO_UNDERSTAND,
        OTHER
    }
}
