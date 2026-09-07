package com.medicare.backend.features.notification;

import com.medicare.backend.features.notification.enums.NotificationType;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NotificationTypeMigrationContractTest {

    private static final String MIGRATION =
            "/db/migration/V36__allow_chat_notification_type.sql";

    @Test
    void notificationEnumAndPostgresConstraintBothIncludeChat() throws IOException {
        String sql = readMigration().replaceAll("\\s+", " ");

        assertEquals("CHAT", NotificationType.CHAT.name());
        assertTrue(sql.contains("DROP CONSTRAINT IF EXISTS notifications_type_check"));
        assertTrue(sql.contains("ADD CONSTRAINT notifications_type_check"));
        assertTrue(sql.contains(
                "type IN ('MEDICATION', 'APPOINTMENT', 'VACCINATION', 'FAMILY', 'GROWTH', 'SYSTEM', 'CHAT')"));
    }

    private String readMigration() throws IOException {
        try (InputStream input = getClass().getResourceAsStream(MIGRATION)) {
            assertNotNull(input, "V36 migration must be available on the test classpath");
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}