package com.medicare.backend.features.aichat.dto.request;

/** A curated, server supplied knowledge item sent to the AI service. */
public record ChatV2KnowledgeSnippet(String ref, String title, String text) {
}
