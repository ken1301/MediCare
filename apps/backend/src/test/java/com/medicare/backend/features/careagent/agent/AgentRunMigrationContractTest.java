package com.medicare.backend.features.careagent.agent;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class AgentRunMigrationContractTest {

    @Test
    void agentRunsKeepNoRawToolData() throws Exception {
        String migration = Files.readString(Path.of(
                "src/main/resources/db/migration/V56__add_care_agent_runs.sql"));

        assertTrue(migration.contains("CREATE TABLE agent_runs"));
        assertTrue(migration.contains("REFERENCES ai_chat_sessions (id) ON DELETE CASCADE"));
        assertTrue(migration.contains("REFERENCES ai_chat_messages (id) ON DELETE SET NULL"));
        assertTrue(migration.contains("REFERENCES action_drafts (id) ON DELETE SET NULL"));
        assertTrue(migration.contains("IN ('RUNNING', 'COMPLETED', 'FAILED', 'CANCELLED')"));
        assertTrue(migration.contains("UNIQUE (user_id, request_key_hash)"));
        assertTrue(migration.contains("WHERE status = 'RUNNING'"));

        String columns = migration.substring(migration.indexOf("CREATE TABLE agent_runs"));
        for (String forbidden : List.of("argument", "question", "tool_result")) {
            assertFalse(columns.contains(forbidden), forbidden);
        }
    }
}
