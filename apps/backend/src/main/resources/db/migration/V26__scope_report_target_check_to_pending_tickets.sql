ALTER TABLE report_tickets
    DROP CONSTRAINT chk_report_tickets_single_target;

ALTER TABLE report_tickets
    ADD CONSTRAINT chk_report_tickets_single_target
    CHECK (
        status <> 'PENDING'
        OR ((reported_post_id IS NOT NULL) <> (reported_chat_message_id IS NOT NULL))
    );
