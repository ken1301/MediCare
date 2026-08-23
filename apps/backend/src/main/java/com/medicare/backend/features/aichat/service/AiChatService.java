package com.medicare.backend.features.aichat.service;

import com.medicare.backend.core.api.PageResponse;
import com.medicare.backend.features.aichat.dto.request.ChatRequest;
import com.medicare.backend.features.aichat.dto.response.AiChatMessageResponse;
import com.medicare.backend.features.aichat.dto.response.ChatResponse;
import org.springframework.data.domain.Pageable;

public interface AiChatService {
    /**
     * Nhận tin nhắn từ user, tiêm bối cảnh y tế từ DB, gọi LLM và trả về phản hồi an toàn.
     */
    default ChatResponse sendMessage(ChatRequest request) {
        return sendMessage(request, null);
    }

    ChatResponse sendMessage(ChatRequest request, String idempotencyKey);

    PageResponse<AiChatMessageResponse> getSessionMessages(Long sessionId, Pageable pageable);
}
