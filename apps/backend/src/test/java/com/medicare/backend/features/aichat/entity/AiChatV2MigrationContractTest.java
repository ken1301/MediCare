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
}
