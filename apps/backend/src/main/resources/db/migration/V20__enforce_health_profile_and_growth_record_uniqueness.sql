DO $$
BEGIN
    IF EXISTS (
        SELECT FROM information_schema.tables
        WHERE table_schema = current_schema() AND table_name = 'health_profiles'
    ) THEN
        IF EXISTS (
            SELECT 1
            FROM health_profiles
            WHERE family_id IS NULL
              AND deleted_at IS NULL
              AND user_id IS NOT NULL
            GROUP BY user_id
            HAVING COUNT(*) > 1
        ) THEN
            RAISE EXCEPTION
                'Cannot add personal profile uniqueness: duplicate active personal profiles exist';
        END IF;

        IF NOT EXISTS (
            SELECT 1
            FROM pg_indexes
            WHERE schemaname = current_schema()
              AND indexname = 'ux_health_profiles_user_standalone'
        ) THEN
            CREATE UNIQUE INDEX ux_health_profiles_user_standalone
                ON health_profiles (user_id)
                WHERE family_id IS NULL
                  AND deleted_at IS NULL
                  AND user_id IS NOT NULL;
        END IF;
    END IF;

    IF EXISTS (
        SELECT FROM information_schema.tables
        WHERE table_schema = current_schema() AND table_name = 'growth_records'
    ) THEN
        IF EXISTS (
            SELECT 1
            FROM growth_records
            GROUP BY health_profile_id, record_date
            HAVING COUNT(*) > 1
        ) THEN
            RAISE EXCEPTION
                'Cannot add growth record uniqueness: duplicate profile and record date pairs exist';
        END IF;

        IF NOT EXISTS (
            SELECT 1
            FROM pg_indexes
            WHERE schemaname = current_schema()
              AND indexname = 'ux_growth_records_profile_record_date'
        ) THEN
            CREATE UNIQUE INDEX ux_growth_records_profile_record_date
                ON growth_records (health_profile_id, record_date);
        END IF;
    END IF;
END $$;
