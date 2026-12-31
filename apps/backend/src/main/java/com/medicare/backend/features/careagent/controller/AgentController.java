package com.medicare.backend.features.careagent.controller;

import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.core.exception.ResourceNotFoundException;
import com.medicare.backend.core.api.ApiResponse;
import com.medicare.backend.features.aichat.exception.AiChatContextMismatchException;
import com.medicare.backend.features.aichat.service.AiChatReadiness;
import com.medicare.backend.features.careagent.CareAgentFeature;
import com.medicare.backend.features.careagent.agent.AgentService;
import com.medicare.backend.features.careagent.dto.AgentMessageRequest;
import com.medicare.backend.features.careagent.dto.AgentRunResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/agent")
@RequiredArgsConstructor
@PreAuthorize("hasRole('USER')")
public class AgentController {

    private static final int MAX_KEY_LENGTH = 128;

    private final CareAgentFeature feature;
    private final AiChatReadiness readiness;
    private final AgentService agent;

    @PostMapping("/messages")
    public ResponseEntity<ApiResponse<AgentRunResponse>> send(
            @RequestHeader(name = "X-Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody AgentMessageRequest request) {
        requireReady();
        if (idempotencyKey == null || idempotencyKey.isBlank() || idempotencyKey.trim().length() > MAX_KEY_LENGTH) {
            throw new BadRequestException("Thiếu mã yêu cầu. Vui lòng thử lại.");
        }
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(ApiResponse.success(agent.send(request, idempotencyKey.trim())));
    }

    @GetMapping("/runs/{runId}")
    public ApiResponse<AgentRunResponse> get(@PathVariable("runId") Long runId) {
        requireReady();
        return ApiResponse.success(agent.get(runId));
    }

    @PostMapping("/runs/{runId}/cancel")
    public ApiResponse<AgentRunResponse> cancel(@PathVariable("runId") Long runId) {
        requireReady();
        return ApiResponse.success(agent.cancel(runId));
    }

    @ExceptionHandler(AiChatContextMismatchException.class)
    public ResponseEntity<ApiResponse<Void>> conversationEnded() {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ApiResponse.error("Cuộc trò chuyện này không còn dùng được. Vui lòng bắt đầu cuộc mới."));
    }

    private void requireReady() {
        feature.requireEnabled();
        if (!readiness.isReady()) {
            throw new ResourceNotFoundException("Tính năng này chưa được bật.");
        }
    }
}
