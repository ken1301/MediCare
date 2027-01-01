package com.medicare.backend.features.ai;

import com.medicare.backend.core.exception.UpstreamServiceException;
import com.medicare.backend.features.aichat.dto.request.ChatV2GatewayRequest;
import com.medicare.backend.features.aichat.dto.response.ChatV2GatewayResponse;
import com.medicare.backend.features.aichat.dto.response.ChatResponse;
import com.medicare.backend.features.careagent.agent.gateway.AgentStepRequest;
import com.medicare.backend.features.careagent.agent.gateway.AgentStepResponse;
import com.medicare.backend.features.careagent.agent.gateway.AgentToolExchange;
import com.medicare.backend.features.ocr.dto.response.StructuredOcrMedicationPayloadDto;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AiGatewayClientContractTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final AtomicReference<CapturedRequest> capturedRequest = new AtomicReference<>();
    private final AtomicInteger requestCount = new AtomicInteger();
    private SimpleMeterRegistry meterRegistry;
    private HttpServer server;

    @BeforeEach
    void startServer() throws IOException {
        meterRegistry = new SimpleMeterRegistry();
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    @Test
    void chatSendsAuthenticatedV1RequestAndDeserializesSnakeCaseResponse() throws Exception {
        respond(
                "/ai/chat",
                200,
                """
                        {
                          "reply": "Health summary",
                          "id": 11,
                          "message_id": 12,
                          "conversation_id": 77,
                          "structured": {
                            "schema_version": "chat.v1",
                            "intent": "general_health",
                            "summary": "Health summary",
                            "advice": ["Stay hydrated"],
                            "risk_level": "low",
                            "follow_up_questions": [],
                            "recommended_actions": [],
                            "safety": {
                              "needs_doctor": false,
                              "needs_emergency": false,
                              "disclaimer": "Test disclaimer"
                            }
                          }
                        }
                        """
        );

        ChatResponse response = client("service-secret").chat("hello", 77L);

        CapturedRequest request = capturedRequest.get();
        JsonNode body = objectMapper.readTree(request.body());
        assertThat(request.method()).isEqualTo("POST");
        assertThat(request.authorization()).isEqualTo("Bearer service-secret");
        assertThat(request.contentType()).startsWith("application/json");
        assertThat(body.get("message").asText()).isEqualTo("hello");
        assertThat(body.get("conversationId").asLong()).isEqualTo(77L);
        assertThat(response.getMessageId()).isEqualTo(12L);
        assertThat(response.getConversationId()).isEqualTo(77L);
        assertThat(response.getStructured().getSchemaVersion()).isEqualTo("chat.v1");
        assertThat(response.getStructured().getRiskLevel()).isEqualTo("low");
        assertMetric("chat", "success");
    }

    @Test
    void chatV2SendsScopedRequestAndReadsStrictV2Envelope() throws Exception {
        respond("/ai/chat", 200, """
                {
                  "reply": "Thông tin chung.",
                  "structured": {
                    "schemaVersion": "chat.v2",
                    "intent": "general_health",
                    "summary": "Tóm tắt.",
                    "advice": [],
                    "riskLevel": "low",
                    "followUpQuestions": [],
                    "recommendedActions": [],
                    "safety": {"needsDoctor": false, "needsEmergency": false, "disclaimer": "Không thay thế bác sĩ."},
                    "sourceRefs": [],
                    "contextUsed": "NONE"
                  }
                }
                """);

        ChatV2GatewayResponse response = client("service-secret").chatV2(
                new ChatV2GatewayRequest("chat.v2", "GENERAL", "Câu hỏi synthetic", "vi-VN", List.of(), null, List.of()));

        JsonNode body = objectMapper.readTree(capturedRequest.get().body());
        assertThat(body.get("schemaVersion").asText()).isEqualTo("chat.v2");
        assertThat(body.get("mode").asText()).isEqualTo("GENERAL");
        assertThat(body.get("knowledgeSnippets").isEmpty()).isTrue();
        assertThat(body.get("profileContext").isNull()).isTrue();
        assertThat(response.structured().schemaVersion()).isEqualTo("chat.v2");
        assertMetric("chat_v2", "success");
    }

    @Test
    void chatV2RejectsLegacyExtraFieldsWithoutLeakingBody() {
        respond("/ai/chat", 200, "{\"reply\":\"private data\",\"id\":1}");

        assertThatThrownBy(() -> client("service-secret").chatV2(
                new ChatV2GatewayRequest("chat.v2", "GENERAL", "synthetic", "vi-VN", List.of(), null, List.of())))
                .isInstanceOf(UpstreamServiceException.class)
                .hasMessageNotContaining("private data");
        assertMetric("chat_v2", "error");
    }

    @Test
    void ocrUsesCanonicalPathAndPreservesTotalQuantity() throws Exception {
        respond(
                "/ai/ocr/medicine/parse",
                200,
                """
                        {
                          "schema_version": "ocr.medication.v1",
                          "document_type": "prescription",
                          "confidence": 0.95,
                          "medications": [{
                            "name": "Paracetamol",
                            "strength": "500mg",
                            "form": "tablet",
                            "dose_instruction": "1 tablet",
                            "frequency": "twice daily",
                            "duration_days": 5,
                            "total_quantity": 10,
                            "route": "oral",
                            "confidence": 0.98,
                            "warnings": []
                          }],
                          "warnings": [],
                          "raw_text": "Paracetamol 500mg",
                          "safety": {
                            "requires_confirmation": true,
                            "can_save_directly": false,
                            "disclaimer": "Verify details"
                          }
                        }
                        """
        );

        StructuredOcrMedicationPayloadDto response =
                client("service-secret").parseMedicine("Paracetamol 500mg");

        JsonNode body = objectMapper.readTree(capturedRequest.get().body());
        assertThat(body.get("raw_text").asText()).isEqualTo("Paracetamol 500mg");
        assertThat(response.getSchemaVersion()).isEqualTo("ocr.medication.v1");
        assertThat(response.getMedications()).singleElement()
                .satisfies(item -> assertThat(item.getTotalQuantity()).isEqualTo(10));
        assertMetric("ocr", "success");
    }

    @Test
    void missingServiceTokenFailsClosedBeforeSendingRequest() {
        respond("/ai/chat", 200, "{}");

        assertThatThrownBy(() -> client("  ").chat("hello", null))
                .isInstanceOf(UpstreamServiceException.class)
                .hasMessage("Dịch vụ AI chưa được cấu hình.");
        assertThat(requestCount).hasValue(0);
        assertMetric("chat", "configuration_error");
    }

    @Test
    void upstreamResponseBodyIsNotReflectedInGatewayError() {
        respond("/ai/chat", 502, "{\"detail\":\"sensitive-upstream-body\"}");

        assertThatThrownBy(() -> client("service-secret").chat("hello", null))
                .isInstanceOf(UpstreamServiceException.class)
                .hasMessage("Dịch vụ AI tạm thời không khả dụng (HTTP 502).")
                .hasMessageNotContaining("sensitive-upstream-body");
        assertMetric("chat", "upstream_error");
    }

    @Test
    void additiveFieldsRemainCompatibleWithLegacyAiResponses() {
        respond(
                "/ai/chat",
                200,
                """
                        {
                          "reply": "Legacy response",
                          "id": 1,
                          "structured": {
                            "intent": "unsupported",
                            "summary": "Legacy response",
                            "advice": [],
                            "risk_level": "low",
                            "follow_up_questions": [],
                            "recommended_actions": [],
                            "safety": {
                              "needs_doctor": false,
                              "needs_emergency": false,
                              "disclaimer": "Legacy disclaimer"
                            }
                          }
                        }
                        """
        );
        respond(
                "/ai/ocr/medicine/parse",
                200,
                """
                        {
                          "schema_version": "ocr.medication.v1",
                          "document_type": "prescription",
                          "confidence": 0.8,
                          "medications": [{
                            "name": "Legacy medicine",
                            "form": "tablet",
                            "route": "oral",
                            "confidence": 0.8,
                            "warnings": []
                          }],
                          "warnings": [],
                          "raw_text": "Legacy medicine",
                          "safety": {
                            "requires_confirmation": true,
                            "can_save_directly": false,
                            "disclaimer": "Legacy disclaimer"
                          }
                        }
                        """
        );

        AiGatewayClient client = client("service-secret");
        ChatResponse response = client.chat("hello", null);
        StructuredOcrMedicationPayloadDto ocrResponse = client.parseMedicine("Legacy medicine");

        assertThat(response.getReply()).isEqualTo("Legacy response");
        assertThat(response.getStructured().getSchemaVersion()).isNull();
        assertThat(ocrResponse.getMedications()).singleElement()
                .satisfies(item -> assertThat(item.getTotalQuantity()).isNull());
    }

    @Test
    void metricsUseOnlyBoundedOperationAndOutcomeTags() {
        respond("/ai/chat", 200, "{\"reply\":\"ok\"}");

        client("service-secret").chat("private prompt", 991L);

        assertThat(meterRegistry.get("medicare.ai.gateway.outcome")
                .tag("operation", "chat").tag("outcome", "success").counter().getId().getTags())
                .extracting(tag -> tag.getKey())
                .containsExactlyInAnyOrder("operation", "outcome");
        assertThat(meterRegistry.get("medicare.ai.gateway.request")
                .tag("operation", "chat").tag("outcome", "success").timer().getId().getTags())
                .extracting(tag -> tag.getKey())
                .containsExactlyInAnyOrder("operation", "outcome");
        assertThat(meterRegistry.get("medicare.ai.gateway.outcome")
                .tag("operation", "chat").tag("outcome", "success").counter().count())
                .isEqualTo(1.0);
        assertThat(meterRegistry.getMeters()).allSatisfy(meter ->
                assertThat(meter.getId().getTags()).allMatch(tag ->
                        tag.getKey().equals("operation") || tag.getKey().equals("outcome")));
    }

    @Test
    void brokenMetricClockDoesNotBlockSuccessfulGatewayResponse() throws Exception {
        respond("/ai/chat", 200, "{\"reply\":\"ok\"}");

        io.micrometer.core.instrument.MeterRegistry brokenRegistry = org.mockito.Mockito.mock(io.micrometer.core.instrument.MeterRegistry.class);
        io.micrometer.core.instrument.MeterRegistry.Config config = org.mockito.Mockito.mock(io.micrometer.core.instrument.MeterRegistry.Config.class);
        org.mockito.Mockito.when(brokenRegistry.config()).thenReturn(config);
        org.mockito.Mockito.when(config.clock()).thenThrow(new IllegalStateException("metrics unavailable"));

        AiGatewayClient brokenMetricClient = new AiGatewayClient(objectMapper, brokenRegistry);
        ReflectionTestUtils.setField(brokenMetricClient, "serviceBaseUrl", baseUrl());
        ReflectionTestUtils.setField(brokenMetricClient, "timeoutMs", 3000);
        ReflectionTestUtils.setField(brokenMetricClient, "serviceToken", "service-secret");

        assertThat(brokenMetricClient.chat("private prompt", null).getReply()).isEqualTo("ok");
        assertThat(requestCount).hasValue(1);
    }

    @Test
    void agentStepSendsToolNamesAndRemainingTime() throws Exception {
        respond("/ai/agent/step", 200, """
                {"type":"tool","tool":"get_dose_history","arguments":{"days":7}}
                """);

        AgentStepResponse step = client("service-secret").agentStep(agentRequest(), Duration.ofSeconds(3));

        JsonNode body = objectMapper.readTree(capturedRequest.get().body());
        assertThat(capturedRequest.get().authorization()).isEqualTo("Bearer service-secret");
        assertThat(body.get("schemaVersion").asText()).isEqualTo("agent.v1");
        assertThat(body.get("tools").get(0).asText()).isEqualTo("get_dose_history");
        assertThat(body.get("timeoutMs").asLong()).isEqualTo(2500);
        assertThat(body.get("toolResults").get(0).get("data").get("code").asText()).isEqualTo("INVALID_ARGUMENTS");
        // Left out when there is none, so an older AI service still accepts the request.
        assertThat(body.has("pendingBooking")).isFalse();
        assertThat(step.wantsTool()).isTrue();
        assertThat(step.arguments()).containsEntry("days", 7);
        assertMetric("agent_step", "success");
    }

    @Test
    void agentStepRejectsUnknownFields() {
        respond("/ai/agent/step", 200, "{\"type\":\"answer\",\"reply\":\"x\",\"debug\":\"private\"}");

        assertThatThrownBy(() -> client("service-secret").agentStep(agentRequest(), Duration.ofSeconds(3)))
                .isInstanceOf(UpstreamServiceException.class)
                .hasMessageNotContaining("private");
    }

    @Test
    void agentStepStopsAtItsOwnTimeout() {
        server.createContext("/ai/agent/step", exchange -> {
            try {
                Thread.sleep(1500);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
            exchange.close();
        });

        // The client-wide timeout is 3 s; the step must give up after its own 300 ms.
        long started = System.nanoTime();
        assertThatThrownBy(() -> client("service-secret").agentStep(agentRequest(), Duration.ofMillis(300)))
                .isInstanceOf(UpstreamServiceException.class);
        assertThat(Duration.ofNanos(System.nanoTime() - started)).isLessThan(Duration.ofMillis(1400));
        assertMetric("agent_step", "timeout");
    }

    private AgentStepRequest agentRequest() {
        return new AgentStepRequest(AgentStepRequest.SCHEMA_VERSION, "Câu hỏi synthetic", "2026-12-31", "Thứ Năm",
                List.of("get_dose_history"), false, null, false, 2500, List.of(),
                List.of(new AgentToolExchange("get_dose_history", java.util.Map.of("days", 99), false,
                        java.util.Map.of("code", "INVALID_ARGUMENTS"))));
    }

    private AiGatewayClient client(String serviceToken) {
        AiGatewayClient client = new AiGatewayClient(objectMapper, meterRegistry);
        ReflectionTestUtils.setField(client, "serviceBaseUrl", baseUrl() + "/");
        ReflectionTestUtils.setField(client, "timeoutMs", 3000);
        ReflectionTestUtils.setField(client, "serviceToken", serviceToken);
        return client;
    }

    private void assertMetric(String operation, String outcome) {
        assertThat(meterRegistry.get("medicare.ai.gateway.outcome")
                .tag("operation", operation).tag("outcome", outcome).counter().count())
                .isEqualTo(1.0);
        assertThat(meterRegistry.get("medicare.ai.gateway.request")
                .tag("operation", operation).tag("outcome", outcome).timer().count())
                .isEqualTo(1L);
    }

    private String baseUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    private void respond(String path, int status, String responseBody) {
        server.createContext(path, exchange -> handle(exchange, status, responseBody));
    }

    private void handle(HttpExchange exchange, int status, String responseBody) throws IOException {
        requestCount.incrementAndGet();
        byte[] requestBody = exchange.getRequestBody().readAllBytes();
        capturedRequest.set(new CapturedRequest(
                exchange.getRequestMethod(),
                exchange.getRequestHeaders().getFirst("Authorization"),
                exchange.getRequestHeaders().getFirst("Content-Type"),
                new String(requestBody, StandardCharsets.UTF_8)
        ));

        byte[] response = responseBody.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, response.length);
        exchange.getResponseBody().write(response);
        exchange.close();
    }

    private record CapturedRequest(
            String method,
            String authorization,
            String contentType,
            String body
    ) {
    }
}
