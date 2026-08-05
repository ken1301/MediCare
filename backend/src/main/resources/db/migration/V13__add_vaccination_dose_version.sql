DO $$
BEGIN
    IF EXISTS (
        SELECT FROM information_schema.tables
        WHERE table_schema = current_schema() AND table_name = 'vaccination_doses'
    ) AND NOT EXISTS (
        SELECT FROM information_schema.columns
        WHERE table_schema = current_schema()
          AND table_name = 'vaccination_doses'
          AND column_name = 'version'
    ) THEN
        ALTER TABLE vaccination_doses ADD COLUMN version bigint NOT NULL DEFAULT 0;
    END IF;
END $$;
