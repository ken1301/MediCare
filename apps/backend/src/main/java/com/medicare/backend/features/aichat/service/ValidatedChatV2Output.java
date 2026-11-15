package com.medicare.backend.features.aichat.service;

import com.medicare.backend.features.aichat.dto.response.ChatV2Source;
import com.medicare.backend.features.aichat.dto.response.ChatV2StructuredResponse;

import java.util.List;

public record ValidatedChatV2Output(
        String reply,
        ChatV2StructuredResponse structured,
        List<ChatV2Source> sources) {
}
