package com.medicare.backend.features.aichat.entity;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;

class AiChatV2MigrationContractTest {

    @Test
    void migrationCreatesConsentLedgerAndMarksPreV2SessionsLegacy() throws Exception {
        String migration = Files.readString(Path.of(
                "src/main/resources/db/migration/V46__add_ai_chat_consent_and_v2_session_scope.sql"));

        assertTrue(migration.contains("CREATE TABLE ai_chat_consents"));
        assertTrue(migration.contains("CREATE TABLE ai_chat_consent_audit"));
        assertTrue(migration.contains("expires_at > granted_at"));
        assertTrue(migration.contains("AI_CHAT_MESSAGE_PROCESSING"));
        assertTrue(migration.contains("AI_CHAT_PROFILE_CONTEXT"));
        assertTrue(migration.contains("UPDATE ai_chat_sessions"));
        assertTrue(migration.contains("SET status = 'LEGACY'"));
        assertTrue(migration.contains("message_consent_id"));
        assertTrue(migration.contains("profile_consent_id"));
    }

    @Test
    void growthCategoryMigrationKeepsTheOtherCategories() throws Exception {
        String migration = Files.readString(Path.of(
                "src/main/resources/db/migration/V47__allow_ai_chat_growth_category.sql"));

        assertTrue(migration.contains("DROP CONSTRAINT chk_ai_chat_consents_allowed_categories"));
        for (String category : java.util.List.of(
                "BASIC_HEALTH", "MEDICATION_SCHEDULE", "VACCINATION_SCHEDULE", "GROWTH_RECORD")) {
            assertTrue(migration.contains("\"" + category + "\""), category);
        }
    }

    @Test
    void latestCategoryMigrationMatchesTheEnum() throws Exception {
        String migration = Files.readString(Path.of(
                "src/main/resources/db/migration/V56__add_care_agent_runs.sql"));

        for (com.medicare.backend.features.aichat.enums.AiChatDataCategory category
                : com.medicare.backend.features.aichat.enums.AiChatDataCategory.values()) {
            assertTrue(migration.contains("\"" + category.name() + "\""), category.name());
        }
    }
}
