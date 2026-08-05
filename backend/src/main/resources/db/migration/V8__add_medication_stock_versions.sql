DO $$
BEGIN
    IF EXISTS (
        SELECT FROM information_schema.tables
        WHERE table_schema = current_schema() AND table_name = 'medication_logs'
    ) AND NOT EXISTS (
        SELECT FROM information_schema.columns
        WHERE table_schema = current_schema()
          AND table_name = 'medication_logs'
          AND column_name = 'version'
    ) THEN
        ALTER TABLE medication_logs ADD COLUMN version bigint NOT NULL DEFAULT 0;
    END IF;

    IF EXISTS (
        SELECT FROM information_schema.tables
        WHERE table_schema = current_schema() AND table_name = 'cabinet_medicines'
    ) AND NOT EXISTS (
        SELECT FROM information_schema.columns
        WHERE table_schema = current_schema()
          AND table_name = 'cabinet_medicines'
          AND column_name = 'version'
    ) THEN
        ALTER TABLE cabinet_medicines ADD COLUMN version bigint NOT NULL DEFAULT 0;
    END IF;
END $$;
