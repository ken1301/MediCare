package com.medicare.backend.features.aichat.service;

import com.medicare.backend.core.api.PageResponse;
import com.medicare.backend.features.aichat.dto.request.ChatRequest;
import com.medicare.backend.features.aichat.dto.response.AiChatMessageResponse;
import com.medicare.backend.features.aichat.dto.response.ChatV2Response;
import org.springframework.data.domain.Pageable;

public interface AiChatService {
    default ChatV2Response sendMessage(ChatRequest request) {
        return sendMessage(request, null);
    }

    ChatV2Response sendMessage(ChatRequest request, String idempotencyKey);

    PageResponse<AiChatMessageResponse> getSessionMessages(Long sessionId, Pageable pageable);
}
