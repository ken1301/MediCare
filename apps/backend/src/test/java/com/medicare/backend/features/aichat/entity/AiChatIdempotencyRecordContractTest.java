package com.medicare.backend.features.aichat.entity;

import com.medicare.backend.core.entity.BaseEntity;
import com.medicare.backend.features.auth.entity.User;
import jakarta.persistence.*;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.time.Instant;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

class AiChatIdempotencyRecordContractTest {

    @Test
    void defaultVersionIsZero() {
        AiChatIdempotencyRecord record = new AiChatIdempotencyRecord();
        assertEquals(0L, record.getVersion());
    }

    @Test
    void entityAnnotationsAndTableConstraintsContract() {
        Class<AiChatIdempotencyRecord> clazz = AiChatIdempotencyRecord.class;

        assertTrue(clazz.isAnnotationPresent(Entity.class), "AiChatIdempotencyRecord must be an @Entity");
        assertTrue(BaseEntity.class.isAssignableFrom(clazz), "AiChatIdempotencyRecord must extend BaseEntity");

        Table table = clazz.getAnnotation(Table.class);
        assertNotNull(table, "AiChatIdempotencyRecord must have @Table annotation");
        assertEquals("ai_chat_idempotency_records", table.name());

        boolean hasUserKeyUniqueConstraint = Arrays.stream(table.uniqueConstraints())
                .anyMatch(uc -> Arrays.asList(uc.columnNames()).containsAll(Arrays.asList("user_id", "key_hash")));
        assertTrue(hasUserKeyUniqueConstraint, "Table must have unique constraint on (user_id, key_hash)");

        boolean hasUserIndex = Arrays.stream(table.indexes())
                .anyMatch(idx -> "user_id".equals(idx.columnList()));
        assertTrue(hasUserIndex, "Table must have index on user_id");

        boolean hasExpiresAtIndex = Arrays.stream(table.indexes())
                .anyMatch(idx -> "expires_at".equals(idx.columnList()));
        assertTrue(hasExpiresAtIndex, "Table must have index on expires_at");
    }

    @Test
    void fieldMappingsAndReflectionConstraintsContract() throws NoSuchFieldException {
        Class<AiChatIdempotencyRecord> clazz = AiChatIdempotencyRecord.class;

        // version
        Field versionField = clazz.getDeclaredField("version");
        assertTrue(versionField.isAnnotationPresent(Version.class), "version field must have @Version");

        // user
        Field userField = clazz.getDeclaredField("user");
        assertEquals(User.class, userField.getType());
        ManyToOne manyToOne = userField.getAnnotation(ManyToOne.class);
        assertNotNull(manyToOne, "user field must be @ManyToOne");
        assertEquals(FetchType.LAZY, manyToOne.fetch(), "user field must be FetchType.LAZY");
        JoinColumn joinColumn = userField.getAnnotation(JoinColumn.class);
        assertNotNull(joinColumn, "user field must have @JoinColumn");
        assertEquals("user_id", joinColumn.name());
        assertFalse(joinColumn.nullable(), "user_id must be NOT NULL");

        // keyHash
        Field keyHashField = clazz.getDeclaredField("keyHash");
        assertEquals(String.class, keyHashField.getType());
        Column keyHashColumn = keyHashField.getAnnotation(Column.class);
        assertNotNull(keyHashColumn);
        assertEquals("key_hash", keyHashColumn.name());
        assertFalse(keyHashColumn.nullable());
        assertEquals(64, keyHashColumn.length());

        // requestHash
        Field requestHashField = clazz.getDeclaredField("requestHash");
        assertEquals(String.class, requestHashField.getType());
        Column requestHashColumn = requestHashField.getAnnotation(Column.class);
        assertNotNull(requestHashColumn);
        assertEquals("request_hash", requestHashColumn.name());
        assertFalse(requestHashColumn.nullable());
        assertEquals(64, requestHashColumn.length());

        // status
        Field statusField = clazz.getDeclaredField("status");
        assertEquals(String.class, statusField.getType());
        Column statusColumn = statusField.getAnnotation(Column.class);
        assertNotNull(statusColumn);
        assertFalse(statusColumn.nullable());
        assertEquals(20, statusColumn.length());

        // responseJson
        Field responseJsonField = clazz.getDeclaredField("responseJson");
        assertEquals(String.class, responseJsonField.getType());
        Column responseJsonColumn = responseJsonField.getAnnotation(Column.class);
        assertNotNull(responseJsonColumn);
        assertEquals("response_json", responseJsonColumn.name());
        assertEquals("TEXT", responseJsonColumn.columnDefinition());

        // conversationId
        Field conversationIdField = clazz.getDeclaredField("conversationId");
        assertEquals(Long.class, conversationIdField.getType());
        Column conversationIdColumn = conversationIdField.getAnnotation(Column.class);
        assertNotNull(conversationIdColumn);
        assertEquals("conversation_id", conversationIdColumn.name());

        // expiresAt
        Field expiresAtField = clazz.getDeclaredField("expiresAt");
        assertEquals(Instant.class, expiresAtField.getType());
        Column expiresAtColumn = expiresAtField.getAnnotation(Column.class);
        assertNotNull(expiresAtColumn);
        assertEquals("expires_at", expiresAtColumn.name());
        assertFalse(expiresAtColumn.nullable());
    }
}
