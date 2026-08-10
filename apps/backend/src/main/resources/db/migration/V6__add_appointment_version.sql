DO $$
BEGIN
    IF EXISTS (
        SELECT FROM information_schema.tables
        WHERE table_schema = current_schema() AND table_name = 'appointments'
    ) THEN
        IF NOT EXISTS (
            SELECT FROM information_schema.columns
            WHERE table_schema = current_schema()
              AND table_name = 'appointments'
              AND column_name = 'version'
        ) THEN
            ALTER TABLE appointments ADD COLUMN version bigint NOT NULL DEFAULT 0;
        END IF;
    END IF;
END $$;
