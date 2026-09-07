-- The chat feature persists CHAT notifications; keep PostgreSQL in sync with
-- NotificationType without rewriting the immutable baseline migration.
ALTER TABLE public.notifications
    DROP CONSTRAINT IF EXISTS notifications_type_check;

ALTER TABLE public.notifications
    ADD CONSTRAINT notifications_type_check
    CHECK (type IN ('MEDICATION', 'APPOINTMENT', 'VACCINATION', 'FAMILY', 'GROWTH', 'SYSTEM', 'CHAT'));