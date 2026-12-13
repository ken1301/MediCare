package com.medicare.backend.features.community;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class GroupPostModerationMigrationContractTest {

    @Test
    void migrationAddsIdempotentPostTombstoneAndVisibilityIndex() throws IOException {
        try (InputStream input = getClass().getResourceAsStream(
                "/db/migration/V52__add_group_post_moderation_tombstone.sql")) {
            assertThat(input).isNotNull();
            String sql = new String(input.readAllBytes(), StandardCharsets.UTF_8).toLowerCase();

            assertThat(sql).contains("add column if not exists deleted_at");
            assertThat(sql).contains("add column if not exists deleted_by_user_id");
            assertThat(sql).contains("fk_group_posts_deleted_by");
            assertThat(sql).contains("references users(id)");
            assertThat(sql).contains("idx_group_posts_moderation_visibility");
        }
    }
}
