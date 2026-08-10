DO $$
BEGIN
    IF EXISTS (
        SELECT FROM information_schema.tables
        WHERE table_schema = current_schema() AND table_name = 'notifications'
    ) THEN
        IF EXISTS (
            SELECT 1
            FROM notifications
            WHERE type = 'MEDICATION'
              AND reference_type = 'MEDICATION_LOG'
              AND reference_id IS NOT NULL
            GROUP BY user_id, reference_type, reference_id
            HAVING COUNT(*) > 1
        ) THEN
            RAISE EXCEPTION
                'Cannot add medication notification idempotency: duplicate user and medication log pairs exist';
        END IF;

        IF NOT EXISTS (
            SELECT 1
            FROM pg_indexes
            WHERE schemaname = current_schema()
              AND indexname = 'ux_notifications_medication_log_delivery'
        ) THEN
            CREATE UNIQUE INDEX ux_notifications_medication_log_delivery
                ON notifications (user_id, reference_type, reference_id)
                WHERE type = 'MEDICATION'
                  AND reference_type = 'MEDICATION_LOG'
                  AND reference_id IS NOT NULL;
        END IF;
    END IF;
END $$;
