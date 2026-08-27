ALTER TABLE group_post_comments
    ADD COLUMN IF NOT EXISTS deleted_at TIMESTAMPTZ;

ALTER TABLE group_post_comments
    ADD COLUMN IF NOT EXISTS deleted_by_user_id BIGINT;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM pg_constraint
        WHERE conname = 'fk_group_post_comments_deleted_by'
    ) THEN
        ALTER TABLE group_post_comments
            ADD CONSTRAINT fk_group_post_comments_deleted_by
            FOREIGN KEY (deleted_by_user_id) REFERENCES users(id);
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_group_post_comments_moderation
    ON group_post_comments (group_post_id, deleted_at, created_at DESC);