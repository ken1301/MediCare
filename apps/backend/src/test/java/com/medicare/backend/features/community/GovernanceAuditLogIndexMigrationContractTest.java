package com.medicare.backend.features.community;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertTrue;

class GovernanceAuditLogIndexMigrationContractTest {

    private static final String MIGRATION =
            "/db/migration/V38__index_group_governance_audit_logs.sql";

    @Test
    void migrationAddsGroupAndRecentOrderingIndexWithoutRewritingBaseline() throws IOException {
        try (InputStream input = getClass().getResourceAsStream(MIGRATION)) {
            assertTrue(input != null, "V38 migration must be available on the test classpath");
            String sql = new String(input.readAllBytes(), StandardCharsets.UTF_8).toLowerCase();

            assertTrue(sql.contains("create index if not exists"));
            assertTrue(sql.contains("idx_group_governance_audit_logs_group_created"));
            assertTrue(sql.contains("group_id, created_at desc, id desc"));
        }
    }
}
