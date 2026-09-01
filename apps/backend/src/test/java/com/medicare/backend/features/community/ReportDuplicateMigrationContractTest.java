package com.medicare.backend.features.community;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReportDuplicateMigrationContractTest {
    private static final String MIGRATION =
            "/db/migration/V31__prevent_duplicate_pending_reports.sql";

    @Test
    void migrationPreservesHistoryAndEnforcesOnePendingReportPerTarget() throws IOException {
        String sql = readMigration().replaceAll("\\s+", " ");

        assertTrue(sql.contains("status = 'PENDING'"));
        assertTrue(sql.contains("ROW_NUMBER() OVER"));
        assertTrue(sql.contains("ORDER BY created_at ASC, id ASC"));
        assertTrue(sql.contains("SET status = 'DISMISSED'"));
        assertTrue(sql.contains("resolved_at = COALESCE(report.resolved_at, NOW())"));
        assertTrue(sql.contains("ux_report_tickets_pending_reporter_post"));
        assertTrue(sql.contains("ux_report_tickets_pending_reporter_message"));
        assertTrue(sql.contains("ux_report_tickets_pending_reporter_comment"));
        assertTrue(sql.contains("WHERE status = 'PENDING' AND reported_post_id IS NOT NULL"));
        assertTrue(sql.contains("WHERE status = 'PENDING' AND reported_chat_message_id IS NOT NULL"));
        assertTrue(sql.contains("WHERE status = 'PENDING' AND reported_comment_id IS NOT NULL"));
    }

    private String readMigration() throws IOException {
        try (InputStream input = getClass().getResourceAsStream(MIGRATION)) {
            assertNotNull(input, "V31 migration must be available on the test classpath");
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
