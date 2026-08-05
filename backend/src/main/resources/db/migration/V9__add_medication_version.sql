DO $$
BEGIN
    IF EXISTS (
        SELECT FROM information_schema.tables
        WHERE table_schema = current_schema() AND table_name = 'medications'
    ) AND NOT EXISTS (
        SELECT FROM information_schema.columns
        WHERE table_schema = current_schema()
          AND table_name = 'medications'
          AND column_name = 'version'
    ) THEN
        ALTER TABLE medications ADD COLUMN version bigint NOT NULL DEFAULT 0;
    END IF;
END $$;
