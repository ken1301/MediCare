package com.medicare.backend.features.aichat.service;

import com.medicare.backend.core.exception.UpstreamServiceException;
import com.medicare.backend.features.aichat.dto.response.AiChatContextFact;
import com.medicare.backend.features.aichat.dto.response.AiChatProfileContext;
import com.medicare.backend.features.aichat.dto.response.ChatV2GatewayResponse;
import com.medicare.backend.features.aichat.dto.response.ChatV2GatewaySafetyResponse;
import com.medicare.backend.features.aichat.dto.response.ChatV2GatewayStructuredResponse;
import com.medicare.backend.features.aichat.dto.response.ChatV2Response;
import com.medicare.backend.features.aichat.dto.response.ChatV2SafetyResponse;
import com.medicare.backend.features.aichat.dto.response.ChatV2Source;
import com.medicare.backend.features.aichat.dto.response.ChatV2StructuredResponse;
import com.medicare.backend.features.aichat.enums.ChatMode;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Component
public class AiChatV2OutputValidator {

    private static final int MAX_REPLY_LENGTH = 4000;
    private static final int MAX_SUMMARY_LENGTH = 2000;
    private static final int MAX_DISCLAIMER_LENGTH = 600;
    private static final int MAX_TEXT_ITEM_LENGTH = 1000;
    private static final Set<String> INTENTS = Set.of(
            "medication_guidance", "symptom_triage", "general_health", "unsupported");
    private static final Set<String> RISK_LEVELS = Set.of("low", "medium", "high", "emergency");
    private static final Set<String> CONTEXT_USAGE = Set.of("NONE", "KNOWLEDGE", "PROFILE_FACTS");
    private static final Set<String> ACTIONS = Set.of(
            "book_doctor", "go_emergency", "track_symptom", "ask_family");
    private static final String KNOWLEDGE_PREFIX = "kb:";

    private final AiChatKnowledgeBase knowledgeBase;

    public AiChatV2OutputValidator(AiChatKnowledgeBase knowledgeBase) {
        this.knowledgeBase = knowledgeBase;
    }

    public ValidatedChatV2Output validate(
            ChatV2GatewayResponse response,
            ChatMode mode,
            AiChatProfileContext profileContext,
            List<KnowledgeEntry> sentKnowledge) {
        if (response == null || response.structured() == null) {
            throw invalidOutput();
        }
        ChatV2GatewayStructuredResponse structured = response.structured();
        ChatV2GatewaySafetyResponse safety = structured.safety();

        requireText(response.reply(), MAX_REPLY_LENGTH);
        requireText(structured.schemaVersion(), 32);
        requireText(structured.intent(), 64);
        requireText(structured.summary(), MAX_SUMMARY_LENGTH);
        requireText(structured.riskLevel(), 32);
        requireText(structured.contextUsed(), 32);
        requireList(structured.advice(), 12, MAX_TEXT_ITEM_LENGTH);
        requireList(structured.followUpQuestions(), 8, MAX_TEXT_ITEM_LENGTH);
        requireList(structured.recommendedActions(), 8, 64);
        requireList(structured.sourceRefs(), 100, 160);
        if (safety == null || safety.needsDoctor() == null || safety.needsEmergency() == null) {
            throw invalidOutput();
        }
        requireText(safety.disclaimer(), MAX_DISCLAIMER_LENGTH);

        if (!"chat.v2".equals(structured.schemaVersion())
                || !INTENTS.contains(structured.intent())
                || !RISK_LEVELS.contains(structured.riskLevel())
                || !CONTEXT_USAGE.contains(structured.contextUsed())) {
            throw invalidOutput();
        }
        for (String action : structured.recommendedActions()) {
            if (!ACTIONS.contains(action)) {
                throw invalidOutput();
            }
        }

        Map<String, AiChatContextFact> allowedProfileFacts = new HashMap<>();
        if (profileContext != null && profileContext.facts() != null) {
            for (AiChatContextFact fact : profileContext.facts()) {
                if (fact == null || fact.ref() == null || allowedProfileFacts.put(fact.ref(), fact) != null) {
                    throw invalidOutput();
                }
            }
        }
        Map<String, KnowledgeEntry> allowedKnowledge = new HashMap<>();
        if (sentKnowledge != null) {
            for (KnowledgeEntry entry : sentKnowledge) {
                if (entry == null || entry.ref() == null || allowedKnowledge.put(entry.ref(), entry) != null) {
                    throw invalidOutput();
                }
            }
        }
        boolean citesProfile = structured.sourceRefs().stream().anyMatch(ref -> !ref.startsWith(KNOWLEDGE_PREFIX));
        String contextUsed = structured.contextUsed();
        if (mode == null
                || (mode == ChatMode.GENERAL && (profileContext != null || "PROFILE_FACTS".equals(contextUsed)))
                || ("PROFILE_FACTS".equals(contextUsed)
                        && (mode != ChatMode.PROFILE || profileContext == null || !citesProfile))
                || ("KNOWLEDGE".equals(contextUsed) && (structured.sourceRefs().isEmpty() || citesProfile))
                || ("NONE".equals(contextUsed) && !structured.sourceRefs().isEmpty())
                || (safety.needsEmergency() != "emergency".equals(structured.riskLevel()))) {
            throw invalidOutput();
        }

        Set<String> uniqueRefs = new HashSet<>();
        List<ChatV2Source> sources = new ArrayList<>(structured.sourceRefs().size());
        for (String ref : structured.sourceRefs()) {
            if (!uniqueRefs.add(ref)) {
                throw invalidOutput();
            }
            if (ref.startsWith(KNOWLEDGE_PREFIX)) {
                // Only entries the backend itself sent for this question may be cited.
                KnowledgeEntry entry = allowedKnowledge.get(ref);
                if (entry == null) {
                    throw invalidOutput();
                }
                sources.add(new ChatV2Source(entry.ref(), ChatV2Source.Kind.KNOWLEDGE, entry.title(), null,
                        entry.sourceUrl(), entry.reviewedAt()));
                continue;
            }
            AiChatContextFact fact = allowedProfileFacts.get(ref);
            if (fact == null || mode != ChatMode.PROFILE) {
                // AI supplied references are usable only if BE sent the exact fact.
                throw invalidOutput();
            }
            sources.add(new ChatV2Source(
                    fact.ref(), ChatV2Source.Kind.PROFILE, fact.label(), fact.updatedAt(), null, null));
        }

        ChatV2SafetyResponse safeSafety = new ChatV2SafetyResponse(
                safety.needsDoctor(), safety.needsEmergency(), safety.disclaimer());
        ChatV2StructuredResponse safeStructured = new ChatV2StructuredResponse(
                "chat.v2",
                structured.intent(),
                structured.summary(),
                List.copyOf(structured.advice()),
                structured.riskLevel(),
                List.copyOf(structured.followUpQuestions()),
                List.copyOf(structured.recommendedActions()),
                safeSafety,
                List.copyOf(structured.sourceRefs()));
        return new ValidatedChatV2Output(response.reply(), safeStructured, List.copyOf(sources));
    }

    public ValidatedChatV2Output validateCached(
            ChatV2Response cached,
            ChatMode mode,
            AiChatProfileContext profileContext) {
        if (cached == null || cached.getStructured() == null
                || cached.getStructured().safety() == null
                || cached.getStructured().sourceRefs() == null) {
            throw invalidOutput();
        }
        ChatV2StructuredResponse structured = cached.getStructured();
        List<String> sourceRefs = structured.sourceRefs();
        ChatV2GatewayResponse gatewayShape = new ChatV2GatewayResponse(
                cached.getReply(),
                new ChatV2GatewayStructuredResponse(
                        structured.schemaVersion(),
                        structured.intent(),
                        structured.summary(),
                        structured.advice(),
                        structured.riskLevel(),
                        structured.followUpQuestions(),
                        structured.recommendedActions(),
                        new ChatV2GatewaySafetyResponse(
                                structured.safety().needsDoctor(),
                                structured.safety().needsEmergency(),
                                structured.safety().disclaimer()),
                        sourceRefs,
                        contextUsedFor(sourceRefs)));
        List<KnowledgeEntry> cachedKnowledge = new ArrayList<>();
        for (String ref : sourceRefs) {
            if (ref.startsWith(KNOWLEDGE_PREFIX)) {
                cachedKnowledge.add(knowledgeBase.find(ref).orElseThrow(this::invalidOutput));
            }
        }
        ValidatedChatV2Output checked = validate(gatewayShape, mode, profileContext, cachedKnowledge);
        // Keep the optional flags of the stored answer so a replay shows the same notes.
        ChatV2SafetyResponse storedSafety = structured.safety();
        ChatV2StructuredResponse checkedStructured = checked.structured();
        ValidatedChatV2Output validated = new ValidatedChatV2Output(checked.reply(),
                new ChatV2StructuredResponse(
                        checkedStructured.schemaVersion(), checkedStructured.intent(), checkedStructured.summary(),
                        checkedStructured.advice(), checkedStructured.riskLevel(),
                        checkedStructured.followUpQuestions(), checkedStructured.recommendedActions(),
                        new ChatV2SafetyResponse(checkedStructured.safety().needsDoctor(),
                                checkedStructured.safety().needsEmergency(), checkedStructured.safety().disclaimer(),
                                storedSafety.inputRedacted(), storedSafety.outputFiltered()),
                        checkedStructured.sourceRefs()),
                checked.sources());
        List<String> responseSourceRefs = cached.getSources() == null
                ? List.of()
                : cached.getSources().stream().map(source -> source == null ? null : source.ref()).toList();
        if (!sourceRefs.equals(responseSourceRefs)) {
            throw invalidOutput();
        }
        return validated;
    }

    private static String contextUsedFor(List<String> sourceRefs) {
        if (sourceRefs.stream().anyMatch(ref -> !ref.startsWith(KNOWLEDGE_PREFIX))) {
            return "PROFILE_FACTS";
        }
        return sourceRefs.isEmpty() ? "NONE" : "KNOWLEDGE";
    }

    private void requireList(List<String> values, int maxItems, int maxLength) {
        if (values == null || values.size() > maxItems) {
            throw invalidOutput();
        }
        values.forEach(value -> requireText(value, maxLength));
    }

    private void requireText(String value, int maxLength) {
        if (value == null || value.isBlank() || value.length() > maxLength) {
            throw invalidOutput();
        }
    }

    private UpstreamServiceException invalidOutput() {
        return new UpstreamServiceException("AI service returned an invalid chat.v2 response.");
    }
}
