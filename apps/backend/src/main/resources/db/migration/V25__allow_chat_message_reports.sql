-- A report targets either a group post or a group chat message.
-- The baseline constraint predates chat-message reports and incorrectly requires a post.
ALTER TABLE report_tickets
    ALTER COLUMN reported_post_id DROP NOT NULL;

ALTER TABLE report_tickets
    ADD CONSTRAINT chk_report_tickets_single_target
    CHECK (
        status <> 'PENDING'
        OR ((reported_post_id IS NOT NULL) <> (reported_chat_message_id IS NOT NULL))
    );
