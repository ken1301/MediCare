package com.medicare.backend.features.aichat.controller;

import com.medicare.backend.core.api.ApiResponse;
import com.medicare.backend.core.api.PageResponse;
import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.features.aichat.dto.request.ChatRequest;
import com.medicare.backend.features.aichat.dto.request.CreateAiChatConsentRequest;
import com.medicare.backend.features.aichat.dto.response.AiChatConsentResponse;
import com.medicare.backend.features.aichat.dto.response.AiChatMessageResponse;
import com.medicare.backend.features.aichat.dto.response.ChatResponse;
import com.medicare.backend.features.aichat.dto.response.AiChatSessionResponse;
import com.medicare.backend.features.aichat.service.AiChatService;
import com.medicare.backend.features.aichat.service.AiChatConsentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import java.util.List;

@RestController
@RequestMapping("/chat")
@RequiredArgsConstructor
@org.springframework.security.access.prepost.PreAuthorize("hasRole('USER')")
public class AiChatController {

    private final AiChatService aiChatService;
    private final AiChatConsentService consentService;

    @Value("${app.features.ai-chat-enabled:false}")
    private boolean aiChatEnabled;

    @PostMapping("/send")
    public ResponseEntity<ApiResponse<ChatResponse>> sendMessage(
            @org.springframework.web.bind.annotation.RequestHeader(name = "X-Idempotency-Key") String idempotencyKey,
            @RequestBody @Valid ChatRequest request) {
        ensureAiChatEnabled();
        ChatResponse response = aiChatService.sendMessage(request, idempotencyKey);
        return ResponseEntity.ok(ApiResponse.success("Đã nhận phản hồi từ AI", response));
    }

    public ResponseEntity<ApiResponse<ChatResponse>> sendMessage(ChatRequest request) {
        return sendMessage(null, request);
    }

    @GetMapping("/consents")
    public ApiResponse<AiChatConsentResponse> getConsentStatus() {
        ensureAiChatEnabled();
        return ApiResponse.success(consentService.status());
    }

    @PostMapping("/consents")
    public ResponseEntity<ApiResponse<AiChatConsentResponse>> grantConsent(
            @org.springframework.web.bind.annotation.RequestHeader(name = "X-Idempotency-Key") String idempotencyKey,
            @RequestBody @Valid CreateAiChatConsentRequest request) {
        ensureAiChatEnabled();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Đã lưu đồng ý xử lý nội dung chat", consentService.grant(request, idempotencyKey)));
    }

    @org.springframework.web.bind.annotation.DeleteMapping("/consents/{consentId}")
    public ResponseEntity<Void> revokeConsent(@PathVariable Long consentId) {
        ensureAiChatEnabled();
        consentService.revoke(consentId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/sessions")
    public ApiResponse<List<AiChatSessionResponse>> getSessions() {
        ensureAiChatEnabled();
        return ApiResponse.success(aiChatService.getSessions());
    }

    @org.springframework.web.bind.annotation.DeleteMapping("/sessions/{sessionId}")
    public ResponseEntity<Void> deleteSession(@PathVariable Long sessionId) {
        ensureAiChatEnabled();
        aiChatService.deleteSession(sessionId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/sessions/{sessionId}/messages")
    public ApiResponse<PageResponse<AiChatMessageResponse>> getSessionMessages(
            @PathVariable("sessionId") Long sessionId,
            @PageableDefault(size = 30, sort = {"createdAt", "id"}, direction = Sort.Direction.DESC) Pageable pageable) {
        ensureAiChatEnabled();
        return ApiResponse.success(aiChatService.getSessionMessages(sessionId, pageable));
    }

    private void ensureAiChatEnabled() {
        if (!aiChatEnabled) {
            throw new BadRequestException("Dịch vụ AI chat tạm thời chưa sẵn sàng. Vui lòng thử lại sau.");
        }
    }
}
