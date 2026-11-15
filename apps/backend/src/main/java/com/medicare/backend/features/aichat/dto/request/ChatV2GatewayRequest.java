package com.medicare.backend.features.aichat.dto.request;

import com.medicare.backend.features.aichat.dto.response.AiChatProfileContext;

import java.util.List;

/** Internal BE to AI request. It contains only context authorized and built by BE. */
public record ChatV2GatewayRequest(
        String schemaVersion,
        String mode,
        String message,
        String locale,
        List<ChatV2KnowledgeSnippet> knowledgeSnippets,
        AiChatProfileContext profileContext) {

    public static final String SCHEMA_VERSION = "chat.v2";
    public static final String LOCALE = "vi-VN";
}
