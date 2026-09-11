DO $$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM information_schema.tables
        WHERE table_schema = current_schema()
          AND table_name = 'health_profiles'
    ) THEN
        ALTER TABLE public.health_profiles
            DROP CONSTRAINT IF EXISTS chk_health_profiles_ownership;

        ALTER TABLE public.health_profiles
            ADD CONSTRAINT chk_health_profiles_ownership
            CHECK (
                deleted_at IS NOT NULL
                OR user_id IS NOT NULL
                OR (family_id IS NOT NULL AND is_child IS TRUE)
            ) NOT VALID;

        ALTER TABLE public.health_profiles
            VALIDATE CONSTRAINT chk_health_profiles_ownership;
    END IF;
END $$;
