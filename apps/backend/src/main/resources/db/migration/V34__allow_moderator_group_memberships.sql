-- The baseline constraint predates the MODERATOR role used by the current
-- domain/service contract. Replace it forward-only so real PostgreSQL accepts
-- role promotions without changing migration history.
ALTER TABLE public.user_group_memberships
    DROP CONSTRAINT IF EXISTS user_group_memberships_group_role_check;

ALTER TABLE public.user_group_memberships
    ADD CONSTRAINT user_group_memberships_group_role_check
    CHECK (group_role IN ('MEMBER', 'MODERATOR', 'HOST'));