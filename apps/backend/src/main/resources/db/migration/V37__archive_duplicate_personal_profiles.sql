DO $$
DECLARE
    duplicate_row RECORD;
    survivor_id BIGINT;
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
    END IF;
END $$;
