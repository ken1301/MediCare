package com.medicare.backend.features.aichat.service;

import com.medicare.backend.core.exception.UpstreamServiceException;
import com.medicare.backend.features.aichat.dto.response.AiChatContextFact;
import com.medicare.backend.features.aichat.dto.response.AiChatProfileContext;
import com.medicare.backend.features.aichat.dto.response.ChatV2GatewayResponse;
import com.medicare.backend.features.aichat.dto.response.ChatV2GatewaySafetyResponse;
import com.medicare.backend.features.aichat.dto.response.ChatV2GatewayStructuredResponse;
import com.medicare.backend.features.aichat.enums.AiChatDataCategory;
import com.medicare.backend.features.aichat.enums.ChatMode;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AiChatV2OutputValidatorTest {

    private final AiChatKnowledgeBase knowledgeBase =
            new AiChatKnowledgeBase(new com.fasterxml.jackson.databind.ObjectMapper());
    private final AiChatV2OutputValidator validator = new AiChatV2OutputValidator(knowledgeBase);

    @Test
    void generalResponseCannotClaimToUseProfileFacts() {
        assertThrows(UpstreamServiceException.class,
                () -> validator.validate(response("chat.v2", "PROFILE_FACTS", List.of("profile:1")),
                        ChatMode.GENERAL, null, List.of()));
    }

    @Test
    void profileResponseCanCiteOnlyFactsActuallySentByBackend() {
        Instant updatedAt = Instant.parse("2026-11-12T08:00:00Z");
        AiChatProfileContext context = new AiChatProfileContext("subject", updatedAt,
                List.of(new AiChatContextFact("profile:1", AiChatDataCategory.BASIC_HEALTH,
                        "Dị ứng đã ghi", "Không có", updatedAt)));

        var accepted = validator.validate(response("chat.v2", "PROFILE_FACTS", List.of("profile:1")),
                ChatMode.PROFILE, context, List.of());
        assertEquals("profile:1", accepted.sources().get(0).ref());
        assertEquals("Dị ứng đã ghi", accepted.sources().get(0).title());

        assertThrows(UpstreamServiceException.class,
                () -> validator.validate(response("chat.v2", "PROFILE_FACTS", List.of("profile:other")),
                        ChatMode.PROFILE, context, List.of()));
    }

    @Test
    void legacySchemaCannotBeMistakenForChatV2() {
        assertThrows(UpstreamServiceException.class,
                () -> validator.validate(response("chat.v1", "NONE", List.of()), ChatMode.GENERAL, null, List.of()));
    }

    @Test
    void emergencyRiskCannotBeReturnedWithEmergencyFlagOff() {
        ChatV2GatewayResponse source = response("chat.v2", "NONE", List.of());
        ChatV2GatewayStructuredResponse previous = source.structured();
        ChatV2GatewayResponse inconsistent = new ChatV2GatewayResponse(source.reply(),
                new ChatV2GatewayStructuredResponse(
                        previous.schemaVersion(), previous.intent(), previous.summary(), previous.advice(),
                        "emergency", previous.followUpQuestions(), previous.recommendedActions(),
                        previous.safety(), previous.sourceRefs(), previous.contextUsed()));

        assertThrows(UpstreamServiceException.class,
                () -> validator.validate(inconsistent, ChatMode.GENERAL, null, List.of()));
    }

    @Test
    void knowledgeRefSentByBackendBecomesALinkedSource() {
        KnowledgeEntry fever = knowledgeBase.find("kb:fever-child").orElseThrow();
        var accepted = validator.validate(response("chat.v2", "KNOWLEDGE", List.of("kb:fever-child")),
                ChatMode.GENERAL, null, List.of(fever));
        assertEquals(1, accepted.sources().size());
        assertEquals(com.medicare.backend.features.aichat.dto.response.ChatV2Source.Kind.KNOWLEDGE,
                accepted.sources().get(0).kind());
        assertEquals(fever.sourceUrl(), accepted.sources().get(0).url());
        assertEquals(fever.reviewedAt(), accepted.sources().get(0).reviewedAt());
    }

    @Test
    void knowledgeRefNotSentIsRefused() {
        assertThrows(UpstreamServiceException.class,
                () -> validator.validate(response("chat.v2", "KNOWLEDGE", List.of("kb:fever-child")),
                        ChatMode.GENERAL, null, List.of()));
    }

    @Test
    void knowledgeWithoutRefsIsRefused() {
        assertThrows(UpstreamServiceException.class,
                () -> validator.validate(response("chat.v2", "KNOWLEDGE", List.of()),
                        ChatMode.GENERAL, null, List.of()));
    }

    @Test
    void profileAnswerMayCiteBothFactsAndKnowledge() {
        Instant updatedAt = Instant.parse("2026-11-12T08:00:00Z");
        AiChatProfileContext context = new AiChatProfileContext("subject", updatedAt,
                List.of(new AiChatContextFact("profile:1", AiChatDataCategory.BASIC_HEALTH,
                        "Dị ứng đã ghi", "Không có", updatedAt)));
        KnowledgeEntry fever = knowledgeBase.find("kb:fever-child").orElseThrow();
        var accepted = validator.validate(
                response("chat.v2", "PROFILE_FACTS", List.of("kb:fever-child", "profile:1")),
                ChatMode.PROFILE, context, List.of(fever));
        assertEquals(2, accepted.sources().size());
    }

    @Test
    void validateCachedAcceptsKnowledgeSourcesAndKeepsSafetyFlags() {
        KnowledgeEntry fever = knowledgeBase.find("kb:fever-child").orElseThrow();
        var first = validator.validate(response("chat.v2", "KNOWLEDGE", List.of("kb:fever-child")),
                ChatMode.GENERAL, null, List.of(fever));
        var flagged = new com.medicare.backend.features.aichat.dto.response.ChatV2StructuredResponse(
                first.structured().schemaVersion(), first.structured().intent(), first.structured().summary(),
                first.structured().advice(), first.structured().riskLevel(), first.structured().followUpQuestions(),
                first.structured().recommendedActions(),
                first.structured().safety().withInputRedacted().withOutputFiltered(),
                first.structured().sourceRefs());
        var cached = com.medicare.backend.features.aichat.dto.response.ChatV2Response.builder()
                .conversationId(1L).messageId(2L).modeApplied(ChatMode.GENERAL)
                .reply(first.reply()).structured(flagged).sources(first.sources()).build();

        var replayed = validator.validateCached(cached, ChatMode.GENERAL, null);

        assertEquals(List.of("kb:fever-child"), replayed.structured().sourceRefs());
        assertEquals(Boolean.TRUE, replayed.structured().safety().inputRedacted());
        assertEquals(Boolean.TRUE, replayed.structured().safety().outputFiltered());
    }

    private ChatV2GatewayResponse response(String schemaVersion, String contextUsed, List<String> refs) {
        return new ChatV2GatewayResponse("Thông tin tổng quát.",
                new ChatV2GatewayStructuredResponse(
                        schemaVersion, "general_health", "Tóm tắt riêng.", List.of("Hỏi bác sĩ khi cần."),
                        "low", List.of(), List.of(),
                        new ChatV2GatewaySafetyResponse(false, false, "Không thay thế bác sĩ."),
                        refs, contextUsed));
    }
}
