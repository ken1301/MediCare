-- Keep one active report per reporter and target while preserving report history.
-- Concurrent requests are protected by the partial unique indexes below.
DO $$
BEGIN
    WITH ranked AS (
        SELECT id,
               ROW_NUMBER() OVER (
                   PARTITION BY reporter_id, reported_post_id
                   ORDER BY created_at ASC, id ASC
               ) AS row_number
        FROM report_tickets
        WHERE status = 'PENDING'
          AND reported_post_id IS NOT NULL
    )
    UPDATE report_tickets report
       SET status = 'DISMISSED',
           resolved_at = COALESCE(report.resolved_at, NOW())
      FROM ranked duplicate
     WHERE report.id = duplicate.id
       AND duplicate.row_number > 1;

    WITH ranked AS (
        SELECT id,
               ROW_NUMBER() OVER (
                   PARTITION BY reporter_id, reported_chat_message_id
                   ORDER BY created_at ASC, id ASC
               ) AS row_number
        FROM report_tickets
        WHERE status = 'PENDING'
          AND reported_chat_message_id IS NOT NULL
    )
    UPDATE report_tickets report
       SET status = 'DISMISSED',
           resolved_at = COALESCE(report.resolved_at, NOW())
      FROM ranked duplicate
     WHERE report.id = duplicate.id
       AND duplicate.row_number > 1;

    WITH ranked AS (
        SELECT id,
               ROW_NUMBER() OVER (
                   PARTITION BY reporter_id, reported_comment_id
                   ORDER BY created_at ASC, id ASC
               ) AS row_number
        FROM report_tickets
        WHERE status = 'PENDING'
          AND reported_comment_id IS NOT NULL
    )
    UPDATE report_tickets report
       SET status = 'DISMISSED',
           resolved_at = COALESCE(report.resolved_at, NOW())
      FROM ranked duplicate
     WHERE report.id = duplicate.id
       AND duplicate.row_number > 1;
END $$;

CREATE UNIQUE INDEX IF NOT EXISTS ux_report_tickets_pending_reporter_post
    ON report_tickets (reporter_id, reported_post_id)
    WHERE status = 'PENDING' AND reported_post_id IS NOT NULL;

CREATE UNIQUE INDEX IF NOT EXISTS ux_report_tickets_pending_reporter_message
    ON report_tickets (reporter_id, reported_chat_message_id)
    WHERE status = 'PENDING' AND reported_chat_message_id IS NOT NULL;

CREATE UNIQUE INDEX IF NOT EXISTS ux_report_tickets_pending_reporter_comment
    ON report_tickets (reporter_id, reported_comment_id)
    WHERE status = 'PENDING' AND reported_comment_id IS NOT NULL;
