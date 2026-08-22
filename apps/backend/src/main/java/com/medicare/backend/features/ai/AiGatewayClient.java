package com.medicare.backend.features.ai;

import com.medicare.backend.core.exception.UpstreamServiceException;
import com.medicare.backend.features.aichat.dto.response.ChatResponse;
import com.medicare.backend.features.ocr.dto.response.StructuredOcrMedicationPayloadDto;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class AiGatewayClient {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    private static final HttpClient HTTP_CLIENT = HttpClient.newBuilder()
            .connectTimeout(CONNECT_TIMEOUT)
            .build();

    private final ObjectMapper objectMapper;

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
        return post("/ai/chat", payload, ChatResponse.class);
    }

    public StructuredOcrMedicationPayloadDto parseMedicine(String rawText) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("raw_text", rawText);
        return post("/ai/ocr/medicine/parse", payload, StructuredOcrMedicationPayloadDto.class);
    }

    private <T> T post(String path, Object payload, Class<T> responseType) {
        if (serviceToken == null || serviceToken.isBlank()) {
            throw new UpstreamServiceException("Dịch vụ AI chưa được cấu hình.");
        }

        try {
            Duration timeout = Duration.ofMillis(Math.max(timeoutMs, 1000));
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(normalizedBaseUrl() + path))
                    .timeout(timeout)
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + serviceToken)
                    .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(payload)))
                    .build();

            HttpResponse<String> response = HTTP_CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new UpstreamServiceException(upstreamError(response.statusCode()));
            }
            return objectMapper.readValue(response.body(), responseType);
        } catch (UpstreamServiceException ex) {
            throw ex;
        } catch (IOException ex) {
            throw new UpstreamServiceException("Không thể đọc phản hồi từ dịch vụ AI.", ex);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new UpstreamServiceException("Yêu cầu AI bị gián đoạn.", ex);
        } catch (IllegalArgumentException ex) {
            throw new UpstreamServiceException("Cấu hình AI service không hợp lệ.", ex);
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
