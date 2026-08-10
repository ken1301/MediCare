DO $$
BEGIN
    IF EXISTS (
        SELECT FROM information_schema.tables
        WHERE table_schema = current_schema() AND table_name = 'booking_requests'
    ) THEN
        IF NOT EXISTS (
            SELECT FROM information_schema.columns
            WHERE table_schema = current_schema()
              AND table_name = 'booking_requests'
              AND column_name = 'version'
        ) THEN
            ALTER TABLE booking_requests ADD COLUMN version bigint NOT NULL DEFAULT 0;
        END IF;
    END IF;
END $$;
