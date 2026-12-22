package com.medicare.backend.features.aichat.controller;

import com.medicare.backend.core.api.ApiResponse;
import com.medicare.backend.core.api.PageResponse;
import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.features.aichat.dto.request.AiChatConsentGrantRequest;
import com.medicare.backend.features.aichat.dto.request.ChatRequest;
import com.medicare.backend.features.aichat.dto.response.AiChatConsentResponse;
import com.medicare.backend.features.aichat.dto.response.AiChatCapabilitiesResponse;
import com.medicare.backend.features.aichat.dto.response.AiChatKnowledgeItemResponse;
import com.medicare.backend.features.aichat.dto.response.AiChatKnowledgeResponse;
import com.medicare.backend.features.aichat.dto.response.AiChatMessageResponse;
import com.medicare.backend.features.aichat.dto.response.ChatV2Response;
import com.medicare.backend.features.aichat.enums.ChatMode;
import com.medicare.backend.features.aichat.service.AiChatConsentGrantResult;
import com.medicare.backend.features.aichat.service.AiChatConsentService;
import com.medicare.backend.features.aichat.service.AiChatService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/chat")
@RequiredArgsConstructor
@Validated
@PreAuthorize("hasRole('USER')")
public class AiChatController {

    private final AiChatService aiChatService;
    private final AiChatConsentService consentService;
    private final com.medicare.backend.features.aichat.service.AiChatKnowledgeBase knowledgeBase;
    private final com.medicare.backend.features.aichat.service.AiChatFeedbackService feedbackService;

    @Value("${app.features.ai-chat-enabled:false}")
    private boolean aiChatEnabled;

    @Value("${app.ai.chat.v2-compatible:false}")
    private boolean pythonChatV2Compatible;

    @Value("${app.ai.chat.disclosures-approved:false}")
    private boolean disclosuresApproved;

    @Value("${app.ai.chat.provider:}")
    private String provider;

    @Value("${app.ai.chat.region:}")
    private String region;

    @Value("${app.ai.chat.retention:}")
    private String retention;

    @Value("${app.ai.chat.privacy-policy-url:}")
    private String privacyPolicyUrl;

    @Value("${app.ai.chat.notice-version:ai-chat-notice.v1}")
    private String noticeVersion = "ai-chat-notice.v1";

    @GetMapping("/capabilities")
    public ApiResponse<AiChatCapabilitiesResponse> getCapabilities() {
        boolean enabled = isAiChatReady();
        AiChatCapabilitiesResponse capabilities = enabled
                ? new AiChatCapabilitiesResponse(true, noticeVersion, List.of(ChatMode.GENERAL, ChatMode.PROFILE),
                        provider.trim(), region.trim(), retention.trim(), privacyPolicyUrl.trim())
                : new AiChatCapabilitiesResponse(false, noticeVersion, List.of(), null, null, null, null);
        return ApiResponse.success(capabilities);
    }

    /** Titles and sources of the curated knowledge set; static content, no AI call. */
    @GetMapping("/knowledge")
    public ApiResponse<AiChatKnowledgeResponse> getKnowledge() {
        List<AiChatKnowledgeItemResponse> items = knowledgeBase.all().stream()
                .map(entry -> new AiChatKnowledgeItemResponse(
                        entry.ref(), entry.title(), "KNOWLEDGE", entry.sourceUrl(), entry.reviewedAt()))
                .toList();
        return ApiResponse.success(new AiChatKnowledgeResponse(knowledgeBase.version(), items));
    }

    @PostMapping("/send")
    public ResponseEntity<ApiResponse<ChatV2Response>> sendMessage(
            @RequestHeader(name = "X-Idempotency-Key") String idempotencyKey,
            @RequestBody @Valid ChatRequest request) {
        ensureAiChatReady();
        ChatV2Response response = aiChatService.sendMessage(request, idempotencyKey);
        return ResponseEntity.ok(ApiResponse.success("Đã nhận phản hồi từ AI", response));
    }

    public ResponseEntity<ApiResponse<ChatV2Response>> sendMessage(ChatRequest request) {
        return sendMessage(null, request);
    }

    @GetMapping("/consents")
    public ApiResponse<List<AiChatConsentResponse>> listConsents(
            @RequestParam(name = "profileId", required = false) @Positive Long profileId) {
        return ApiResponse.success(consentService.list(profileId));
    }

    @PostMapping("/consents")
    public ResponseEntity<ApiResponse<AiChatConsentResponse>> grantConsent(
            @RequestHeader(name = "X-Idempotency-Key") String idempotencyKey,
            @RequestBody @Valid AiChatConsentGrantRequest request) {
        ensureAiChatReady();
        AiChatConsentGrantResult result = consentService.grant(request, idempotencyKey);
        HttpStatus status = result.replayed() ? HttpStatus.OK : HttpStatus.CREATED;
        return ResponseEntity.status(status)
                .body(ApiResponse.success("Consent recorded", result.consent()));
    }

    @DeleteMapping("/consents/{consentId}")
    public ResponseEntity<Void> revokeConsent(@PathVariable("consentId") @Positive Long consentId) {
        consentService.revoke(consentId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/sessions/{sessionId}/messages")
    public ApiResponse<PageResponse<AiChatMessageResponse>> getSessionMessages(
            @PathVariable("sessionId") Long sessionId,
            @PageableDefault(size = 30, sort = {"createdAt", "id"}, direction = Sort.Direction.DESC) Pageable pageable) {
        ensureAiChatReady();
        return ApiResponse.success(aiChatService.getSessionMessages(sessionId, pageable));
    }

    @PostMapping("/messages/{messageId}/feedback")
    public ApiResponse<com.medicare.backend.features.aichat.dto.response.AiChatFeedbackResponse> submitFeedback(
            @PathVariable("messageId") @Positive Long messageId,
            @RequestBody @Valid com.medicare.backend.features.aichat.dto.request.AiChatFeedbackRequest request) {
        ensureAiChatReady();
        return ApiResponse.success(feedbackService.submit(messageId, request));
    }

    private void ensureAiChatReady() {
        if (!isAiChatReady()) {
            throw new BadRequestException("Dịch vụ AI chat tạm thời chưa sẵn sàng. Vui lòng thử lại sau.");
        }
    }

    private boolean isAiChatReady() {
        // Every switch defaults to off; the prod profile pins them off as well.
        return aiChatEnabled
                && pythonChatV2Compatible
                && disclosuresApproved
                && hasApprovedDisclosureConfiguration();
    }

    private boolean hasApprovedDisclosureConfiguration() {
        if (isBlank(provider) || isBlank(region) || isBlank(retention) || isBlank(privacyPolicyUrl)) {
            return false;
        }
        try {
            URI uri = URI.create(privacyPolicyUrl.trim());
            return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null;
        } catch (IllegalArgumentException invalidUrl) {
            return false;
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
