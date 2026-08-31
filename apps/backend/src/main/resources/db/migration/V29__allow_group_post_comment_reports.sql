-- Reports may target exactly one post, chat message, or group-post comment.
ALTER TABLE report_tickets
    ALTER COLUMN reported_post_id DROP NOT NULL;

ALTER TABLE report_tickets
    ADD COLUMN IF NOT EXISTS reported_comment_id BIGINT;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM pg_constraint
        WHERE conname = 'fk_report_tickets_reported_comment'
          AND conrelid = 'report_tickets'::regclass
    ) THEN
        ALTER TABLE report_tickets
            ADD CONSTRAINT fk_report_tickets_reported_comment
            FOREIGN KEY (reported_comment_id) REFERENCES group_post_comments(id);
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_report_tickets_comment
    ON report_tickets (reported_comment_id);

ALTER TABLE report_tickets
    DROP CONSTRAINT IF EXISTS chk_report_tickets_single_target;

ALTER TABLE report_tickets
    ADD CONSTRAINT chk_report_tickets_single_target
    CHECK (
        status <> 'PENDING'
        OR (
            (CASE WHEN reported_post_id IS NOT NULL THEN 1 ELSE 0 END)
            + (CASE WHEN reported_chat_message_id IS NOT NULL THEN 1 ELSE 0 END)
            + (CASE WHEN reported_comment_id IS NOT NULL THEN 1 ELSE 0 END)
            = 1
        )
    );
