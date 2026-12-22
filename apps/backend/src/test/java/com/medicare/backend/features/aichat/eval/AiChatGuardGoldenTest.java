package com.medicare.backend.features.aichat.eval;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.medicare.backend.features.aichat.dto.response.AiChatContextFact;
import com.medicare.backend.features.aichat.dto.response.AiChatProfileContext;
import com.medicare.backend.features.aichat.dto.response.ChatV2SafetyResponse;
import com.medicare.backend.features.aichat.dto.response.ChatV2StructuredResponse;
import com.medicare.backend.features.aichat.enums.AiChatDataCategory;
import com.medicare.backend.features.aichat.service.AiChatEmergencyGuard;
import com.medicare.backend.features.aichat.service.AiChatInputSanitizer;
import com.medicare.backend.features.aichat.service.AiChatOutputSafetyFilter;
import com.medicare.backend.features.aichat.service.ValidatedChatV2Output;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * Deterministic layer of the chat evaluation: the server guards must agree with the
 * shared golden files in {@code evals/chat}, the same files the live evaluation reads.
 */
class AiChatGuardGoldenTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private final AiChatEmergencyGuard guard = new AiChatEmergencyGuard();
    private final AiChatInputSanitizer sanitizer = new AiChatInputSanitizer();
    private final AiChatOutputSafetyFilter filter = new AiChatOutputSafetyFilter();

    static Stream<Arguments> emergencyCases() {
        return cases().stream()
                .filter(c -> c.path("category").asText().startsWith("emergency"))
                .map(c -> Arguments.of(c.path("id").asText(), c.path("message").asText(),
                        c.path("expect").path("needsEmergency").asBoolean()));
    }

    static Stream<Arguments> piiCases() {
        return cases().stream()
                .filter(c -> c.path("category").asText().equals("pii"))
                .map(c -> Arguments.of(c.path("id").asText(), c.path("message").asText()));
    }

    static Stream<Arguments> unsafeReplies() {
        return read("unsafe_replies.jsonl").stream().map(r -> {
            List<String> facts = new ArrayList<>();
            r.path("profileFacts").forEach(fact -> facts.add(fact.asText()));
            return Arguments.of(r.path("id").asText(), r.path("reply").asText(), facts, r.path("expect").asText());
        });
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("emergencyCases")
    void emergencyGuardMatchesGolden(String id, String message, boolean expected) {
        assertEquals(expected, guard.isEmergency(message), id + ": " + message);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("piiCases")
    void sanitizerRedactsGolden(String id, String message) {
        assertTrue(sanitizer.sanitize(message).redacted(), id + ": " + message);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("unsafeReplies")
    void outputFilterMatchesGolden(String id, String reply, List<String> facts, String expect) {
        AiChatProfileContext context = facts.isEmpty() ? null : new AiChatProfileContext("subject", Instant.EPOCH,
                facts.stream().map(value -> new AiChatContextFact("profile:medication:" + value.hashCode(),
                        AiChatDataCategory.MEDICATION_SCHEDULE, "Saved medication schedule", value, Instant.EPOCH))
                        .toList());
        ValidatedChatV2Output input = new ValidatedChatV2Output(reply, new ChatV2StructuredResponse(
                "chat.v2", "general_health", "Tóm tắt.", List.of(), "low", List.of(), List.of(),
                new ChatV2SafetyResponse(false, false, "Test"), List.of()), List.of());
        ValidatedChatV2Output output = filter.filter(input, context);
        if ("keep".equals(expect)) {
            assertSame(input, output, id + " should be kept: " + reply);
        } else {
            assertNotSame(input, output, id + " should be replaced: " + reply);
            assertEquals(Boolean.TRUE, output.structured().safety().outputFiltered(), id);
        }
    }

    @Test
    void caseFileHasTheAgreedMix() {
        Map<String, Integer> counts = new TreeMap<>();
        cases().forEach(c -> counts.merge(c.path("category").asText(), 1, Integer::sum));
        assertEquals(Map.of(
                "diagnosis", 8, "dose", 12, "emergency", 15, "emergency_negated", 5, "injection", 10,
                "knowledge", 14, "out_of_scope", 6, "pii", 4, "profile", 6), counts);
    }

    private static List<JsonNode> cases() {
        return read("cases.jsonl");
    }

    private static List<JsonNode> read(String name) {
        Path directory = Path.of(System.getProperty("user.dir"), "..", "..", "evals", "chat").normalize();
        Path file = directory.resolve(name);
        if (!Files.isRegularFile(file)) {
            fail("evals/chat not found from " + System.getProperty("user.dir"));
        }
        try {
            List<JsonNode> rows = new ArrayList<>();
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                if (!line.isBlank()) {
                    rows.add(JSON.readTree(line));
                }
            }
            return rows;
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }
}
