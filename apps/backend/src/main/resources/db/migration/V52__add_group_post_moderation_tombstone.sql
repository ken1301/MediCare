ALTER TABLE group_posts
    ADD COLUMN IF NOT EXISTS deleted_at TIMESTAMPTZ;

ALTER TABLE group_posts
    ADD COLUMN IF NOT EXISTS deleted_by_user_id BIGINT;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM pg_constraint
        WHERE conname = 'fk_group_posts_deleted_by'
    ) THEN
        ALTER TABLE group_posts
            ADD CONSTRAINT fk_group_posts_deleted_by
            FOREIGN KEY (deleted_by_user_id) REFERENCES users(id);
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_group_posts_moderation_visibility
    ON group_posts (community_group_id, status, deleted_at, created_at DESC, id DESC);
