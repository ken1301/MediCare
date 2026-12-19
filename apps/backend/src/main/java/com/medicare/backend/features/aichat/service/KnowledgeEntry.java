package com.medicare.backend.features.aichat.service;

import java.time.LocalDate;
import java.util.List;

/** One curated, sourced knowledge item that may be sent to the AI service. */
public record KnowledgeEntry(
        String ref,
        String title,
        String text,
        List<String> keywords,
        String sourceName,
        String sourceUrl,
        LocalDate reviewedAt) {
}
