package com.medicare.backend.features.aichat.dto.request;

/** One earlier turn of the same chat session, oldest first. Role is "user" or "assistant". */
public record ChatV2HistoryTurn(String role, String content) {
}
