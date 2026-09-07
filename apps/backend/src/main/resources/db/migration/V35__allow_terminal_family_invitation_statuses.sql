-- Keep the invitation lifecycle enum and PostgreSQL enforcement aligned.
-- Adding the new constraint remains fail-closed if existing rows contain an
-- unsupported status; operators must reconcile invalid data before migration.
ALTER TABLE public.family_invitations
    DROP CONSTRAINT IF EXISTS family_invitations_status_check;

ALTER TABLE public.family_invitations
    ADD CONSTRAINT family_invitations_status_check
    CHECK (status IN ('PENDING', 'ACCEPTED', 'REJECTED', 'CANCELLED', 'EXPIRED'));