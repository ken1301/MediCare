package com.medicare.backend.features.aichat.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** The curated Vietnamese knowledge set, read once from {@code ai-knowledge/vi.json}. */
@Component
public class AiChatKnowledgeBase {

    static final String RESOURCE = "ai-knowledge/vi.json";

    private final String version;
    private final List<KnowledgeEntry> entries;
    private final Map<String, KnowledgeEntry> byRef;

    public AiChatKnowledgeBase(ObjectMapper objectMapper) {
        try (InputStream input = new ClassPathResource(RESOURCE).getInputStream()) {
            JsonNode root = objectMapper.readTree(input);
            this.version = root.path("version").asText(null);
            List<KnowledgeEntry> loaded = new ArrayList<>();
            Map<String, KnowledgeEntry> index = new LinkedHashMap<>();
            for (JsonNode item : root.path("items")) {
                List<String> keywords = new ArrayList<>();
                item.path("keywords").forEach(keyword -> keywords.add(keyword.asText()));
                KnowledgeEntry entry = new KnowledgeEntry(
                        item.path("ref").asText(),
                        item.path("title").asText(),
                        item.path("text").asText(),
                        List.copyOf(keywords),
                        item.path("sourceName").asText(),
                        item.path("sourceUrl").asText(),
                        LocalDate.parse(item.path("reviewedAt").asText()));
                if (index.put(entry.ref(), entry) != null) {
                    throw new IllegalStateException("Duplicate knowledge ref " + entry.ref());
                }
                loaded.add(entry);
            }
            this.entries = List.copyOf(loaded);
            this.byRef = Map.copyOf(index);
        } catch (IOException exception) {
            throw new UncheckedIOException("Could not read " + RESOURCE, exception);
        }
    }

    public List<KnowledgeEntry> all() {
        return entries;
    }

    public Optional<KnowledgeEntry> find(String ref) {
        return Optional.ofNullable(ref == null ? null : byRef.get(ref));
    }

    public String version() {
        return version;
    }
}
