-- Family dependents are owned by a family instead of a login account.
ALTER TABLE public.health_profiles
    ALTER COLUMN user_id DROP NOT NULL;

DO $$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM public.health_profiles
        WHERE user_id IS NULL
          AND (family_id IS NULL OR is_child IS NOT TRUE)
    ) THEN
        RAISE EXCEPTION
            'Cannot enforce health profile ownership: invalid ownerless profiles exist';
    END IF;

    IF NOT EXISTS (
        SELECT 1
        FROM pg_constraint
        WHERE conname = 'chk_health_profiles_ownership'
          AND conrelid = 'public.health_profiles'::regclass
    ) THEN
        ALTER TABLE public.health_profiles
            ADD CONSTRAINT chk_health_profiles_ownership
            CHECK (
                user_id IS NOT NULL
                OR (family_id IS NOT NULL AND is_child IS TRUE)
            ) NOT VALID;
    END IF;
END $$;

ALTER TABLE public.health_profiles
    VALIDATE CONSTRAINT chk_health_profiles_ownership;
