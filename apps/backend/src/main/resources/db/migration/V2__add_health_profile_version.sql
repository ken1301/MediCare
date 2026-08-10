DO $$
BEGIN
    IF EXISTS (
        SELECT FROM information_schema.tables
        WHERE table_schema = current_schema() AND table_name = 'health_profiles'
    ) THEN
        IF NOT EXISTS (
            SELECT FROM information_schema.columns
            WHERE table_schema = current_schema() AND table_name = 'health_profiles' AND column_name = 'version'
        ) THEN
            ALTER TABLE health_profiles ADD COLUMN version bigint NOT NULL DEFAULT 0;
        END IF;
    END IF;
END $$;
