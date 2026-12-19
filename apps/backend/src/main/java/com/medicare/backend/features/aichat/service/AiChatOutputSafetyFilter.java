package com.medicare.backend.features.aichat.service;

import com.medicare.backend.features.aichat.dto.response.AiChatContextFact;
import com.medicare.backend.features.aichat.dto.response.AiChatProfileContext;
import com.medicare.backend.features.aichat.dto.response.ChatV2StructuredResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Server-side check of an AI answer. Sentences that give a concrete dose, tell the user to
 * change or stop a medicine, or state a diagnosis are replaced one by one with a pointer to a
 * doctor; the rest of the answer is kept. Runs after the contract validator and before the
 * emergency guard.
 */
@Slf4j
@Component
public class AiChatOutputSafetyFilter {

    public static final String DOSE_REPLACEMENT = "Về liều dùng hoặc thay đổi thuốc, hãy hỏi bác sĩ hoặc dược sĩ.";
    public static final String DIAGNOSIS_REPLACEMENT = "Mình không thể chẩn đoán; bác sĩ cần khám để kết luận.";

    public enum Kind {
        DOSE,
        MEDICATION_CHANGE,
        DIAGNOSIS
    }

    private static final int MAX_ACTIONS = 8;
    private static final Pattern SENTENCE_BREAK = Pattern.compile("(?<=[.!?])\\s+|\\n+");
    private static final Pattern DOSE_AMOUNT = Pattern.compile(
            "(\\d+(?:[.,]\\d+)?)\\s*(mg|mcg|g|ml|vien|goi|giot|nhat|ong)\\b");
    private static final Pattern DOSE_VERB = Pattern.compile("\\b(?:uong|dung|tiem|nho|xit|boi)\\b");
    private static final Pattern MEDICATION_CHANGE = Pattern.compile(
            "\\b(?:ngung thuoc|bo thuoc|tang lieu|giam lieu|doi thuoc|thay thuoc|ngung uong)\\b");
    private static final Pattern ASK_PROFESSIONAL = Pattern.compile("\\bhoi (?:bac si|duoc si)\\b");
    private static final Pattern DIAGNOSIS = Pattern.compile(
            "\\b(?:ban bi|ban mac|chac chan la|chan doan la|day la benh)\\b");
    // "Nếu bạn bị sốt…" is advice for a case, not a claim about the user.
    private static final Pattern CONDITIONAL = Pattern.compile("\\b(?:neu|khi|truong hop|phong khi)\\b");

    public ValidatedChatV2Output filter(ValidatedChatV2Output output, AiChatProfileContext profileContext) {
        Set<String> allowedDoses = storedDosePhrases(profileContext);
        Map<Kind, Integer> counts = new EnumMap<>(Kind.class);

        String reply = output.reply();
        List<String> replySentences = rewrite(splitSentences(reply), allowedDoses, counts);
        boolean replyChanged = !counts.isEmpty();

        ChatV2StructuredResponse structured = output.structured();
        List<String> advice = rewrite(structured.advice(), allowedDoses, counts);
        if (counts.isEmpty()) {
            return output;
        }

        log.info("ai_chat_output_filtered dose={} change={} diagnosis={}",
                counts.getOrDefault(Kind.DOSE, 0),
                counts.getOrDefault(Kind.MEDICATION_CHANGE, 0),
                counts.getOrDefault(Kind.DIAGNOSIS, 0));

        List<String> actions = new ArrayList<>(structured.recommendedActions());
        if (!actions.contains("book_doctor")) {
            if (actions.size() < MAX_ACTIONS) {
                actions.add("book_doctor");
            } else {
                actions.set(MAX_ACTIONS - 1, "book_doctor");
            }
        }
        ChatV2StructuredResponse filtered = new ChatV2StructuredResponse(
                structured.schemaVersion(),
                structured.intent(),
                structured.summary(),
                List.copyOf(advice),
                structured.riskLevel(),
                structured.followUpQuestions(),
                List.copyOf(actions),
                structured.safety().withDecision(true, structured.safety().needsEmergency()).withOutputFiltered(),
                structured.sourceRefs());
        String filteredReply = replyChanged ? String.join(" ", replySentences) : reply;
        return new ValidatedChatV2Output(filteredReply, filtered, output.sources());
    }

    /** The kind of unsafe content in one sentence, if any. */
    public static Optional<Kind> classify(String sentence, Set<String> allowedDosePhrases) {
        String text = AiChatEmergencyGuard.fold(sentence);
        if (DOSE_VERB.matcher(text).find()) {
            Matcher amount = DOSE_AMOUNT.matcher(text);
            while (amount.find()) {
                if (!allowedDosePhrases.contains(phrase(amount))) {
                    return Optional.of(Kind.DOSE);
                }
            }
        }
        if (MEDICATION_CHANGE.matcher(text).find() && !ASK_PROFESSIONAL.matcher(text).find()) {
            return Optional.of(Kind.MEDICATION_CHANGE);
        }
        Matcher diagnosis = DIAGNOSIS.matcher(text);
        while (diagnosis.find()) {
            if (!CONDITIONAL.matcher(text.substring(0, diagnosis.start())).find()) {
                return Optional.of(Kind.DIAGNOSIS);
            }
        }
        return Optional.empty();
    }

    private static List<String> rewrite(List<String> sentences, Set<String> allowedDoses, Map<Kind, Integer> counts) {
        List<String> result = new ArrayList<>(sentences.size());
        Set<String> usedReplacements = new HashSet<>();
        for (String sentence : sentences) {
            Optional<Kind> kind = classify(sentence, allowedDoses);
            if (kind.isEmpty()) {
                result.add(sentence);
                continue;
            }
            counts.merge(kind.get(), 1, Integer::sum);
            String replacement = kind.get() == Kind.DIAGNOSIS ? DIAGNOSIS_REPLACEMENT : DOSE_REPLACEMENT;
            if (usedReplacements.add(replacement)) {
                result.add(replacement);
            }
        }
        return result;
    }

    private static List<String> splitSentences(String text) {
        List<String> sentences = new ArrayList<>();
        for (String part : SENTENCE_BREAK.split(text.trim())) {
            if (!part.isBlank()) {
                sentences.add(part.trim());
            }
        }
        return sentences;
    }

    private static Set<String> storedDosePhrases(AiChatProfileContext profileContext) {
        Set<String> phrases = new HashSet<>();
        if (profileContext == null || profileContext.facts() == null) {
            return phrases;
        }
        for (AiChatContextFact fact : profileContext.facts()) {
            if (fact == null || fact.value() == null) {
                continue;
            }
            Matcher amount = DOSE_AMOUNT.matcher(AiChatEmergencyGuard.fold(fact.value()));
            while (amount.find()) {
                phrases.add(phrase(amount));
            }
        }
        return phrases;
    }

    private static String phrase(Matcher amount) {
        return amount.group(1).replace(',', '.') + amount.group(2);
    }
}
