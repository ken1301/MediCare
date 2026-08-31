package com.medicare.backend.features.community;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReportTargetMigrationContractTest {
    private static final String MIGRATION = "/db/migration/V25__allow_chat_message_reports.sql";
    private static final String COMMENT_MIGRATION = "/db/migration/V29__allow_group_post_comment_reports.sql";

    @Test
    void v25PreservesHistoricalTicketsWhileValidatingPendingTargets() throws IOException {
        String sql = readMigration().replaceAll("\\s+", " ");
        int dropNotNull = sql.indexOf("ALTER COLUMN reported_post_id DROP NOT NULL");
        int statusScope = sql.indexOf("status <> 'PENDING'");
        int singleTargetCheck = sql.indexOf("(reported_post_id IS NOT NULL) <> (reported_chat_message_id IS NOT NULL)");

        assertTrue(dropNotNull >= 0);
        assertTrue(statusScope > dropNotNull);
        assertTrue(singleTargetCheck > statusScope);
        assertTrue(sql.contains("ADD CONSTRAINT chk_report_tickets_single_target"));
    }

    @Test
    void v29AddsCommentTargetAndExtendsSinglePendingTargetCheck() throws IOException {
        String sql = readMigration(COMMENT_MIGRATION).replaceAll("\\s+", " ");

        assertTrue(sql.contains("ADD COLUMN IF NOT EXISTS reported_comment_id BIGINT"));
        assertTrue(sql.contains("fk_report_tickets_reported_comment"));
        assertTrue(sql.contains("idx_report_tickets_comment"));
        assertTrue(sql.contains("reported_comment_id IS NOT NULL"));
        assertTrue(sql.contains("= 1"));
    }

    private String readMigration() throws IOException {
        return readMigration(MIGRATION);
    }

    private String readMigration(String migration) throws IOException {
        try (InputStream input = getClass().getResourceAsStream(migration)) {
            assertNotNull(input, "V25 migration must be available on the test classpath");
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
