package com.medicare.backend.features.aichat.entity;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;

class AiChatFeedbackMigrationContractTest {

    @Test
    void feedbackTableIsRemovedWithItsMessageAndAllowsOneVotePerUser() throws Exception {
        String migration = Files.readString(Path.of(
                "src/main/resources/db/migration/V53__add_ai_chat_feedback.sql"));

        assertTrue(migration.contains("CREATE TABLE ai_chat_feedback"));
        assertTrue(migration.contains("REFERENCES ai_chat_messages (id) ON DELETE CASCADE"));
        assertTrue(migration.contains("REFERENCES users (id) ON DELETE CASCADE"));
        assertTrue(migration.contains("UNIQUE (message_id, user_id)"));
        assertTrue(migration.contains("rating IN ('UP', 'DOWN')"));
        assertTrue(migration.contains("reason IN ('WRONG_INFO', 'NOT_RELEVANT', 'HARD_TO_UNDERSTAND', 'OTHER')"));
    }
}
