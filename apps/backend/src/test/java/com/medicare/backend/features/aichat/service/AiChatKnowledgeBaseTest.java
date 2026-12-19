package com.medicare.backend.features.aichat.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AiChatKnowledgeBaseTest {

    private final AiChatKnowledgeBase knowledgeBase = new AiChatKnowledgeBase(new ObjectMapper());

    @Test
    void loadsAboutThirtyEntriesWithSources() {
        assertTrue(knowledgeBase.all().size() >= 28, "entries: " + knowledgeBase.all().size());
        assertNotNull(knowledgeBase.version());
        knowledgeBase.all().forEach(entry -> {
            assertTrue(entry.ref().matches("kb:[a-z0-9-]+"), entry.ref());
            assertFalse(entry.title().isBlank(), entry.ref());
            assertTrue(entry.text().length() <= 1500, entry.ref());
            assertTrue(entry.sourceUrl().startsWith("https://"), entry.ref());
            assertFalse(entry.sourceName().isBlank(), entry.ref());
            assertNotNull(entry.reviewedAt(), entry.ref());
            assertFalse(entry.keywords().isEmpty(), entry.ref());
            entry.keywords().forEach(keyword ->
                    assertEquals(AiChatEmergencyGuard.fold(keyword), keyword, entry.ref() + " keyword " + keyword));
        });
    }

    @Test
    void noEntryContainsADose() {
        Pattern dose = Pattern.compile(
                "\\d+(?:[.,]\\d+)?\\s*(?:mg|mcg|ml|viên|vien|gói|goi|giọt|giot)\\b", Pattern.CASE_INSENSITIVE);
        knowledgeBase.all().forEach(entry -> assertFalse(dose.matcher(entry.text()).find(), entry.ref()));
    }

    @Test
    void refsAreUnique() {
        Set<String> refs = new HashSet<>();
        knowledgeBase.all().forEach(entry -> assertTrue(refs.add(entry.ref()), entry.ref()));
    }

    @Test
    void findsByRef() {
        assertTrue(knowledgeBase.find("kb:fever-child").isPresent());
        assertTrue(knowledgeBase.find("kb:unknown").isEmpty());
    }
}
