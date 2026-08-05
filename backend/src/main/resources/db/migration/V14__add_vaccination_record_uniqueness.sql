DO $$
BEGIN
    IF EXISTS (
        SELECT FROM information_schema.tables
        WHERE table_schema = current_schema()
          AND table_name = 'vaccination_records'
    ) THEN
        IF EXISTS (
            SELECT 1
            FROM vaccination_records
            GROUP BY health_profile_id, lower(vaccine_name)
            HAVING COUNT(*) > 1
        ) THEN
            RAISE EXCEPTION
                'Cannot add vaccination record uniqueness: duplicate normalized profile and vaccine pairs exist';
        END IF;

        IF NOT EXISTS (
            SELECT 1
            FROM pg_indexes
            WHERE schemaname = current_schema()
              AND indexname = 'ux_vaccination_records_profile_vaccine_name'
        ) THEN
            CREATE UNIQUE INDEX ux_vaccination_records_profile_vaccine_name
                ON vaccination_records (health_profile_id, lower(vaccine_name));
        END IF;
    END IF;
END $$;
