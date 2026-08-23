package com.medicare.backend.features.aichat.entity;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

class AiChatIdempotencyMigrationContractTest {

    private static final String MIGRATION_PATH = "/db/migration/V24__add_ai_chat_idempotency_records.sql";

    @Test
    void migrationScriptContractVerification() throws IOException {
        String sql;
        try (InputStream is = getClass().getResourceAsStream(MIGRATION_PATH)) {
            assertNotNull(is, "Migration script V24__add_ai_chat_idempotency_records.sql must exist");
            sql = new String(is.readAllBytes(), StandardCharsets.UTF_8);
        }

        // Table creation
        assertTrue(sql.contains("CREATE TABLE ai_chat_idempotency_records")
                        || sql.contains("CREATE TABLE public.ai_chat_idempotency_records"),
                "Migration V24 must create ai_chat_idempotency_records table");

        // Foreign Key
        assertTrue(sql.contains("REFERENCES users(id)") || sql.contains("REFERENCES public.users(id)"),
                "Migration V24 must have foreign key to users(id)");

        // Unique constraint user_id and key_hash
        assertTrue(sql.contains("user_id") && sql.contains("key_hash"),
                "Migration V24 must reference user_id and key_hash");
        assertTrue(sql.contains("UNIQUE"), "Migration V24 must contain UNIQUE constraint");

        // Status check constraint
        assertTrue(sql.contains("CHECK") && sql.contains("IN_PROGRESS") && sql.contains("COMPLETED"),
                "Migration V24 status check constraint must restrict to IN_PROGRESS and COMPLETED");

        // Expires_at index / column
        assertTrue(sql.contains("expires_at"), "Migration V24 must include expires_at");
        assertTrue(sql.contains("idx_ai_chat_idempotency_expires_at") || sql.contains("INDEX"),
                "Migration V24 must include expires_at index");

        // User index
        assertTrue(sql.contains("idx_ai_chat_idempotency_user"), "Migration V24 must include user_id index");

        // Must NOT contain destructive statements against old migrations/tables
        String upperSql = sql.toUpperCase();
        assertFalse(upperSql.contains("DROP TABLE"), "Migration V24 must not drop tables");
        assertFalse(upperSql.contains("DROP COLUMN"), "Migration V24 must not drop columns");
        assertFalse(upperSql.contains("ALTER TABLE USERS DROP"), "Migration V24 must not mutate users table destructively");
    }
}
