DO $$
BEGIN
    IF EXISTS (
        SELECT FROM information_schema.tables
        WHERE table_schema = current_schema()
          AND table_name = 'vaccination_doses'
    ) THEN
        IF EXISTS (
            SELECT 1
            FROM vaccination_doses
            GROUP BY vaccination_record_id, dose_number
            HAVING COUNT(*) > 1
        ) THEN
            RAISE EXCEPTION
                'Cannot add vaccination dose uniqueness: duplicate record and dose number pairs exist';
        END IF;

        IF NOT EXISTS (
            SELECT 1
            FROM pg_indexes
            WHERE schemaname = current_schema()
              AND indexname = 'ux_vaccination_doses_record_dose_number'
        ) THEN
            CREATE UNIQUE INDEX ux_vaccination_doses_record_dose_number
                ON vaccination_doses (vaccination_record_id, dose_number);
        END IF;
    END IF;
END $$;
