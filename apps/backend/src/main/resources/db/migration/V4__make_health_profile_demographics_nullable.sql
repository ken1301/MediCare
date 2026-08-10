-- Registration creates an incomplete profile; profile setup fills these fields later.
ALTER TABLE public.health_profiles
    ALTER COLUMN date_of_birth DROP NOT NULL,
    ALTER COLUMN gender DROP NOT NULL;
