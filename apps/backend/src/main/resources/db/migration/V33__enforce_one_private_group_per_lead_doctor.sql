-- Preserve existing data and fail closed if the one-clinic-per-doctor
-- invariant is already violated. Operators must reconcile duplicates before
-- this forward-only migration is applied; no community history is deleted.
DO $$
BEGIN
    IF EXISTS (
        SELECT lead_doctor_id
        FROM public.chat_groups
        WHERE is_private IS TRUE
          AND lead_doctor_id IS NOT NULL
        GROUP BY lead_doctor_id
        HAVING COUNT(*) > 1
    ) THEN
        RAISE EXCEPTION 'Duplicate private clinic groups exist for a lead doctor; reconcile data before applying V33';
    END IF;
END $$;

CREATE UNIQUE INDEX IF NOT EXISTS ux_chat_groups_private_lead_doctor
    ON public.chat_groups (lead_doctor_id)
    WHERE is_private IS TRUE AND lead_doctor_id IS NOT NULL;