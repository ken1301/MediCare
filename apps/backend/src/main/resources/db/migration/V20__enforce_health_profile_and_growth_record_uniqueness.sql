DO $$
DECLARE
    duplicate_row RECORD;
    survivor_id BIGINT;
    merged_weight NUMERIC(5,2);
    merged_height NUMERIC(5,1);
    merged_head NUMERIC(4,1);
    merged_notes TEXT;
BEGIN
    IF EXISTS (
        SELECT FROM information_schema.tables
        WHERE table_schema = current_schema() AND table_name = 'health_profiles'
    ) THEN
        -- Keep the oldest personal profile as the canonical record and archive duplicates.
        -- Child records remain attached to their original profile so medical history is not
        -- silently merged across conflicting medication, appointment, or vaccination data.
        FOR duplicate_row IN
            SELECT user_id
            FROM health_profiles
            WHERE family_id IS NULL
              AND deleted_at IS NULL
              AND user_id IS NOT NULL
            GROUP BY user_id
            HAVING COUNT(*) > 1
        LOOP
            SELECT id
            INTO survivor_id
            FROM health_profiles
            WHERE user_id = duplicate_row.user_id
              AND family_id IS NULL
              AND deleted_at IS NULL
            ORDER BY created_at ASC, id ASC
            LIMIT 1;

            UPDATE profile_privacy_grants
            SET revoked_at = COALESCE(revoked_at, NOW()),
                updated_at = NOW()
            WHERE profile_id IN (
                SELECT id
                FROM health_profiles
                WHERE user_id = duplicate_row.user_id
                  AND family_id IS NULL
                  AND deleted_at IS NULL
                  AND id <> survivor_id
            )
              AND revoked_at IS NULL;

            UPDATE health_profiles
            SET deleted_at = COALESCE(deleted_at, NOW()),
                updated_at = NOW()
            WHERE user_id = duplicate_row.user_id
              AND family_id IS NULL
              AND deleted_at IS NULL
              AND id <> survivor_id;
        END LOOP;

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
        -- Legacy clients could create more than one record for the same profile/day.
        -- Keep the oldest id, merge the newest non-null value for each measurement,
        -- then remove only the redundant rows before enforcing the business key.
        FOR duplicate_row IN
            SELECT health_profile_id, record_date
            FROM growth_records
            GROUP BY health_profile_id, record_date
            HAVING COUNT(*) > 1
        LOOP
            survivor_id := NULL;
            merged_weight := NULL;
            merged_height := NULL;
            merged_head := NULL;
            merged_notes := NULL;

            SELECT MIN(id)
            INTO survivor_id
            FROM growth_records
            WHERE health_profile_id = duplicate_row.health_profile_id
              AND record_date = duplicate_row.record_date;

            SELECT weight_kg
            INTO merged_weight
            FROM growth_records
            WHERE health_profile_id = duplicate_row.health_profile_id
              AND record_date = duplicate_row.record_date
              AND weight_kg IS NOT NULL
            ORDER BY updated_at DESC, id DESC
            LIMIT 1;

            SELECT height_cm
            INTO merged_height
            FROM growth_records
            WHERE health_profile_id = duplicate_row.health_profile_id
              AND record_date = duplicate_row.record_date
              AND height_cm IS NOT NULL
            ORDER BY updated_at DESC, id DESC
            LIMIT 1;

            SELECT head_circumference_cm
            INTO merged_head
            FROM growth_records
            WHERE health_profile_id = duplicate_row.health_profile_id
              AND record_date = duplicate_row.record_date
              AND head_circumference_cm IS NOT NULL
            ORDER BY updated_at DESC, id DESC
            LIMIT 1;

            SELECT notes
            INTO merged_notes
            FROM growth_records
            WHERE health_profile_id = duplicate_row.health_profile_id
              AND record_date = duplicate_row.record_date
              AND NULLIF(BTRIM(notes), '') IS NOT NULL
            ORDER BY updated_at DESC, id DESC
            LIMIT 1;

            UPDATE growth_records
            SET weight_kg = merged_weight,
                height_cm = merged_height,
                head_circumference_cm = merged_head,
                notes = merged_notes,
                bmi = CASE
                    WHEN merged_weight IS NOT NULL
                         AND merged_height IS NOT NULL
                         AND merged_height > 0
                    THEN ROUND(merged_weight / POWER(merged_height / 100, 2), 1)
                    ELSE NULL
                END,
                updated_at = GREATEST(
                    updated_at,
                    (SELECT MAX(source.updated_at)
                     FROM growth_records source
                     WHERE source.health_profile_id = duplicate_row.health_profile_id
                       AND source.record_date = duplicate_row.record_date)
                )
            WHERE id = survivor_id;

            DELETE FROM growth_records
            WHERE health_profile_id = duplicate_row.health_profile_id
              AND record_date = duplicate_row.record_date
              AND id <> survivor_id;
        END LOOP;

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
