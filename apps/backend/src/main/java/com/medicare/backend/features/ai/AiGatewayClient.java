package com.medicare.backend.features.ai;

import com.medicare.backend.core.exception.UpstreamServiceException;
import com.medicare.backend.features.aichat.dto.response.ChatResponse;
import com.medicare.backend.features.aichat.dto.request.ChatV2GatewayRequest;
import com.medicare.backend.features.aichat.dto.response.ChatV2GatewayResponse;
import com.medicare.backend.features.careagent.agent.gateway.AgentStepRequest;
import com.medicare.backend.features.careagent.agent.gateway.AgentStepResponse;
import com.medicare.backend.features.ocr.dto.response.StructuredOcrMedicationPayloadDto;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.DeserializationFeature;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpTimeoutException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class AiGatewayClient {

    private static final String METRIC_REQUEST = "medicare.ai.gateway.request";
    private static final String METRIC_OUTCOME = "medicare.ai.gateway.outcome";
    private static final String TAG_OPERATION = "operation";
    private static final String TAG_OUTCOME = "outcome";
    private static final String OPERATION_CHAT = "chat";
    private static final String OPERATION_CHAT_V2 = "chat_v2";
    private static final String OPERATION_AGENT_STEP = "agent_step";
    private static final String OPERATION_OCR = "ocr";
    private static final String OUTCOME_SUCCESS = "success";
    private static final String OUTCOME_CONFIGURATION_ERROR = "configuration_error";
    private static final String OUTCOME_UPSTREAM_ERROR = "upstream_error";
    private static final String OUTCOME_TIMEOUT = "timeout";
    private static final String OUTCOME_INTERRUPTED = "interrupted";
    private static final String OUTCOME_ERROR = "error";

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    private static final HttpClient HTTP_CLIENT = HttpClient.newBuilder()
            .connectTimeout(CONNECT_TIMEOUT)
            .build();

    private final ObjectMapper objectMapper;
    private final MeterRegistry meterRegistry;

    @Value("${app.ai.service-base-url:http://localhost:8000}")
    private String serviceBaseUrl;

    @Value("${app.ai.timeout-ms:15000}")
    private int timeoutMs;

    @Value("${app.ai.service-token:}")
    private String serviceToken;

    public ChatResponse chat(String message, Long conversationId) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("message", message);
        if (conversationId != null) {
            payload.put("conversationId", conversationId);
        }
        return post(OPERATION_CHAT, "/ai/chat", payload, ChatResponse.class);
    }

    /** V2 is deliberately separate from the legacy chat mapper and OCR path. */
    public ChatV2GatewayResponse chatV2(ChatV2GatewayRequest request) {
        return post(OPERATION_CHAT_V2, "/ai/chat", request, ChatV2GatewayResponse.class, true);
    }

    /** One agent step. The caller owns the turn's time budget, so it passes how long this step may take. */
    public AgentStepResponse agentStep(AgentStepRequest request, Duration timeout) {
        return post(OPERATION_AGENT_STEP, "/ai/agent/step", request, AgentStepResponse.class, true, timeout);
    }

    public StructuredOcrMedicationPayloadDto parseMedicine(String rawText) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("raw_text", rawText);
        return post(OPERATION_OCR, "/ai/ocr/medicine/parse", payload, StructuredOcrMedicationPayloadDto.class);
    }

    private <T> T post(String operation, String path, Object payload, Class<T> responseType) {
        return post(operation, path, payload, responseType, false);
    }

    private <T> T post(
            String operation, String path, Object payload, Class<T> responseType, boolean strictResponse) {
        return post(operation, path, payload, responseType, strictResponse,
                Duration.ofMillis(Math.max(timeoutMs, 1000)));
    }

    private <T> T post(
            String operation,
            String path,
            Object payload,
            Class<T> responseType,
            boolean strictResponse,
            Duration timeout) {
        Timer.Sample sample = null;
        String outcome = OUTCOME_ERROR;
        try {
            try {
                sample = Timer.start(meterRegistry);
            } catch (RuntimeException ignored) {
                // A broken metrics registry must not block the AI request.
            }
            if (serviceToken == null || serviceToken.isBlank()) {
                outcome = OUTCOME_CONFIGURATION_ERROR;
                throw new UpstreamServiceException("Dịch vụ AI chưa được cấu hình.");
            }

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(normalizedBaseUrl() + path))
                    .timeout(timeout)
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + serviceToken)
                    .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(payload)))
                    .build();

            HttpResponse<String> response = HTTP_CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                outcome = OUTCOME_UPSTREAM_ERROR;
                throw new UpstreamServiceException(upstreamError(response.statusCode()));
            }

            T result = strictResponse
                    ? objectMapper.readerFor(responseType)
                            .with(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                            .readValue(response.body())
                    : objectMapper.readValue(response.body(), responseType);
            outcome = OUTCOME_SUCCESS;
            return result;
        } catch (UpstreamServiceException ex) {
            throw ex;
        } catch (IOException ex) {
            outcome = ex instanceof HttpTimeoutException ? OUTCOME_TIMEOUT : OUTCOME_ERROR;
            throw new UpstreamServiceException("Không thể đọc phản hồi từ dịch vụ AI.", ex);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            outcome = OUTCOME_INTERRUPTED;
            throw new UpstreamServiceException("Yêu cầu AI bị gián đoạn.", ex);
        } catch (IllegalArgumentException ex) {
            outcome = OUTCOME_CONFIGURATION_ERROR;
            throw new UpstreamServiceException("Cấu hình AI service không hợp lệ.", ex);
        } finally {
            recordMetrics(sample, operation, outcome);
        }
    }

    private void recordMetrics(Timer.Sample sample, String operation, String outcome) {
        try {
            meterRegistry.counter(METRIC_OUTCOME, TAG_OPERATION, operation, TAG_OUTCOME, outcome).increment();
            if (sample != null) {
                sample.stop(meterRegistry.timer(METRIC_REQUEST, TAG_OPERATION, operation, TAG_OUTCOME, outcome));
            }
        } catch (RuntimeException metricException) {
            // Observability must never change the AI boundary's business result.
        }
    }

    private String normalizedBaseUrl() {
        return serviceBaseUrl.endsWith("/")
                ? serviceBaseUrl.substring(0, serviceBaseUrl.length() - 1)
                : serviceBaseUrl;
    }

    private String upstreamError(int statusCode) {
        return "Dịch vụ AI tạm thời không khả dụng (HTTP " + statusCode + ").";
    }
}
