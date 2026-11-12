package com.medicare.backend.features.aichat.service;

import com.medicare.backend.core.api.PageResponse;
import com.medicare.backend.features.aichat.dto.request.ChatRequest;
import com.medicare.backend.features.aichat.dto.response.AiChatMessageResponse;
import com.medicare.backend.features.aichat.dto.response.ChatResponse;
import org.springframework.data.domain.Pageable;

public interface AiChatService {
    /** Processes an authorized chat request. V2 provider calls remain fail-closed until supported upstream. */
    default ChatResponse sendMessage(ChatRequest request) {
        return sendMessage(request, null);
    }

    ChatResponse sendMessage(ChatRequest request, String idempotencyKey);

    PageResponse<AiChatMessageResponse> getSessionMessages(Long sessionId, Pageable pageable);
}
