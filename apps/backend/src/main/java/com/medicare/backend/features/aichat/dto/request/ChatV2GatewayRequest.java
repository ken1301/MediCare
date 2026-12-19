package com.medicare.backend.features.aichat.dto.request;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.medicare.backend.features.aichat.dto.response.AiChatProfileContext;

import java.util.List;

/** Internal BE to AI request. It contains only context authorized and built by BE. */
public record ChatV2GatewayRequest(
        String schemaVersion,
        String mode,
        String message,
        String locale,
        List<ChatV2KnowledgeSnippet> knowledgeSnippets,
        AiChatProfileContext profileContext,
        @JsonInclude(JsonInclude.Include.NON_EMPTY) List<ChatV2HistoryTurn> history) {

    public static final String SCHEMA_VERSION = "chat.v2";
    public static final String LOCALE = "vi-VN";
    public static final int MAX_HISTORY_MESSAGES = 12;
    public static final int MAX_HISTORY_CONTENT = 1000;
}
