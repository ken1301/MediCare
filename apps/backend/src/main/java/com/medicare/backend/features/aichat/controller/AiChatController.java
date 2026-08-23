package com.medicare.backend.features.aichat.controller;

import com.medicare.backend.core.api.ApiResponse;
import com.medicare.backend.core.api.PageResponse;
import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.features.aichat.dto.request.ChatRequest;
import com.medicare.backend.features.aichat.dto.response.AiChatMessageResponse;
import com.medicare.backend.features.aichat.dto.response.ChatResponse;
import com.medicare.backend.features.aichat.service.AiChatService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/chat")
@RequiredArgsConstructor
@org.springframework.security.access.prepost.PreAuthorize("hasAnyRole('USER', 'DOCTOR', 'ADMIN')")
public class AiChatController {

    private final AiChatService aiChatService;

    @Value("${app.features.ai-chat-enabled:false}")
    private boolean aiChatEnabled;

    @PostMapping("/send")
    public ResponseEntity<ApiResponse<ChatResponse>> sendMessage(
            @org.springframework.web.bind.annotation.RequestHeader(name = "X-Idempotency-Key", required = false) String idempotencyKey,
            @RequestBody @Valid ChatRequest request) {
        ensureAiChatEnabled();
        ChatResponse response = aiChatService.sendMessage(request, idempotencyKey);
        return ResponseEntity.ok(ApiResponse.success("Đã nhận phản hồi từ AI", response));
    }

    public ResponseEntity<ApiResponse<ChatResponse>> sendMessage(ChatRequest request) {
        return sendMessage(null, request);
    }

    @GetMapping("/sessions/{sessionId}/messages")
    public ApiResponse<PageResponse<AiChatMessageResponse>> getSessionMessages(
            @PathVariable("sessionId") Long sessionId,
            @PageableDefault(size = 30, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        ensureAiChatEnabled();
        return ApiResponse.success(aiChatService.getSessionMessages(sessionId, pageable));
    }

    private void ensureAiChatEnabled() {
        if (!aiChatEnabled) {
            throw new BadRequestException("AI chat đang tạm tắt. Hãy bật APP_FEATURE_AI_CHAT_ENABLED và cấu hình AI provider thật.");
        }
    }
}
