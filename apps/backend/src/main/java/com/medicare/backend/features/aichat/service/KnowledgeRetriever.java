package com.medicare.backend.features.aichat.service;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Picks the knowledge entries that match a question by keyword overlap on folded text.
 * No vectors: a keyword list per entry is enough for about thirty curated items.
 */
@Component
public class KnowledgeRetriever {

    static final int MAX_RESULTS = 3;

    private final AiChatKnowledgeBase knowledgeBase;

    public KnowledgeRetriever(AiChatKnowledgeBase knowledgeBase) {
        this.knowledgeBase = knowledgeBase;
    }

    public List<KnowledgeEntry> retrieve(String message) {
        return retrieve(message, null);
    }

    /**
     * A follow-up such as "Còn người lớn thì sao?" names no topic of its own, so the user's
     * previous question also counts, at half the weight of the current one: a new topic still
     * ranks first.
     */
    public List<KnowledgeEntry> retrieve(String message, String previousUserMessage) {
        if (message == null || message.isBlank()) {
            return List.of();
        }
        String text = keywordText(message);
        String previous = previousUserMessage == null || previousUserMessage.isBlank()
                ? null
                : keywordText(previousUserMessage);
        List<Scored> scored = new ArrayList<>();
        List<KnowledgeEntry> entries = knowledgeBase.all();
        for (int index = 0; index < entries.size(); index++) {
            KnowledgeEntry entry = entries.get(index);
            int score = 0;
            for (String keyword : entry.keywords()) {
                if (text.contains(" " + keyword + " ")) {
                    score += 2;
                }
                if (previous != null && previous.contains(" " + keyword + " ")) {
                    score += 1;
                }
            }
            if (score >= 1) {
                scored.add(new Scored(entry, score, index));
            }
        }
        return scored.stream()
                .sorted(Comparator.comparingInt(Scored::score).reversed().thenComparingInt(Scored::order))
                .limit(MAX_RESULTS)
                .map(Scored::entry)
                .toList();
    }

    private static String keywordText(String value) {
        return " " + AiChatEmergencyGuard.fold(value).replaceAll("[^a-z0-9]+", " ").trim() + " ";
    }

    private record Scored(KnowledgeEntry entry, int score, int order) {
    }
}
