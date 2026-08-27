package com.medicare.backend.features.community;

import com.medicare.backend.features.community.entity.ChatGroup;
import com.medicare.backend.features.community.entity.GroupPost;
import com.medicare.backend.features.community.entity.UserGroupMembership;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CommunityGroupForeignKeyMigrationContractTest {

    private static final String MIGRATION =
        "/db/migration/V17__repoint_community_group_foreign_keys.sql";

    @Test
    void entityRelationshipsUseTheCanonicalChatGroupsTable() throws NoSuchFieldException {
        Table table = ChatGroup.class.getAnnotation(Table.class);
        JoinColumn membershipGroup = UserGroupMembership.class
            .getDeclaredField("group")
            .getAnnotation(JoinColumn.class);
        JoinColumn postGroup = GroupPost.class
            .getDeclaredField("chatGroup")
            .getAnnotation(JoinColumn.class);

        assertNotNull(table);
        assertNotNull(membershipGroup);
        assertNotNull(postGroup);
        assertEquals("chat_groups", table.name());
        assertEquals("community_group_id", membershipGroup.name());
        assertEquals("community_group_id", postGroup.name());
    }

    @Test
    void migrationPreservesLegacyDataBeforeRepointingBothForeignKeys() throws IOException {
        String sql = readMigration().replaceAll("\\s+", " ");

        int ambiguityGuard = sql.indexOf("RAISE EXCEPTION");
        int legacyCopy = sql.indexOf("INSERT INTO public.chat_groups");
        int oldConstraintDrop = sql.indexOf("DROP CONSTRAINT fk2jhd8g16lswoxo7thx1ydi4y4");
        int membershipRemap = sql.indexOf("UPDATE public.user_group_memberships membership");
        int newConstraint = sql.indexOf("ADD CONSTRAINT fk_user_group_memberships_chat_group");

        assertTrue(ambiguityGuard >= 0);
        assertTrue(legacyCopy > ambiguityGuard);
        assertTrue(oldConstraintDrop > legacyCopy);
        assertTrue(membershipRemap > oldConstraintDrop);
        assertTrue(newConstraint > membershipRemap);
        assertTrue(sql.contains("DROP CONSTRAINT fk2jhd8g16lswoxo7thx1ydi4y4"));
        assertTrue(sql.contains("DROP CONSTRAINT fkk3tcgfix2g839h9d88325rbdo"));
        assertTrue(sql.contains(
            "ADD CONSTRAINT fk_user_group_memberships_chat_group " +
                "FOREIGN KEY (community_group_id) REFERENCES public.chat_groups (id)"
        ));
        assertTrue(sql.contains(
            "ADD CONSTRAINT fk_group_posts_chat_group " +
                "FOREIGN KEY (community_group_id) REFERENCES public.chat_groups (id)"
        ));
        assertTrue(sql.contains("canonical_group.name IS DISTINCT FROM legacy_group.name"));
        assertTrue(sql.contains("UPDATE public.group_posts post"));
        assertFalse(sql.contains("REFERENCES public.community_groups (id)"));
    }

    @Test
    void migrationSupportsAlreadyCanonicalSchemaWithoutLegacyTable() throws IOException {
        String sql = readMigration().replaceAll("\\s+", " ");

        assertTrue(sql.contains("to_regclass('public.community_groups')"));
        assertTrue(sql.contains("Canonical table public.chat_groups does not exist"));
        assertTrue(sql.contains("Orphaned community group references detected"));
        assertTrue(sql.contains("constraint_row.confrelid = 'public.chat_groups'::regclass"));
        assertTrue(sql.contains("ADD CONSTRAINT fk_user_group_memberships_chat_group"));
        assertTrue(sql.contains("ADD CONSTRAINT fk_group_posts_chat_group"));
    }

    private String readMigration() throws IOException {
        try (InputStream input = getClass().getResourceAsStream(MIGRATION)) {
            assertNotNull(input, "V17 migration must be available on the test classpath");
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
