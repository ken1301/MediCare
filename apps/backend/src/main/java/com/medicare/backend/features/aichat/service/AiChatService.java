package com.medicare.backend.features.aichat.service;

import com.medicare.backend.core.api.PageResponse;
import com.medicare.backend.features.aichat.dto.request.ChatRequest;
import com.medicare.backend.features.aichat.dto.response.AiChatMessageResponse;
import com.medicare.backend.features.aichat.dto.response.ChatResponse;
import com.medicare.backend.features.aichat.dto.response.AiChatSessionResponse;
import org.springframework.data.domain.Pageable;

import java.util.List;

public interface AiChatService {
    /**
     * Nhận tin nhắn GENERAL đã được đồng ý xử lý, dùng lịch sử giới hạn của session và gọi AI.
     */
    default ChatResponse sendMessage(ChatRequest request) {
        return sendMessage(request, null);
    }

    ChatResponse sendMessage(ChatRequest request, String idempotencyKey);

    PageResponse<AiChatMessageResponse> getSessionMessages(Long sessionId, Pageable pageable);

    List<AiChatSessionResponse> getSessions();

    void deleteSession(Long sessionId);
}
