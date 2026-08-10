-- The active JPA model stores community groups in chat_groups. The baseline
-- accidentally kept two foreign keys pointed at the retired community_groups
-- table. Preserve every unambiguous legacy reference before correcting them.

LOCK TABLE public.community_groups,
    public.chat_groups,
    public.user_group_memberships,
    public.group_posts
    IN SHARE ROW EXCLUSIVE MODE;

-- A referenced ID that names different groups in the legacy and canonical
-- tables has two possible meanings. Stop for manual review instead of silently
-- assigning memberships or posts to the wrong group.
DO $$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM (
            SELECT community_group_id
            FROM public.user_group_memberships
            UNION
            SELECT community_group_id
            FROM public.group_posts
        ) referenced_group
        JOIN public.community_groups legacy_group
            ON legacy_group.id = referenced_group.community_group_id
        JOIN public.chat_groups canonical_group
            ON canonical_group.id = referenced_group.community_group_id
        WHERE canonical_group.name IS DISTINCT FROM legacy_group.name
    ) THEN
        RAISE EXCEPTION
            'Ambiguous community group IDs detected; reconcile legacy and canonical groups before migration';
    END IF;
END $$;

-- Copy only legacy groups that are still referenced and do not already have a
-- canonical row with the same unique business name. Generated IDs avoid
-- collisions with unrelated canonical groups.
INSERT INTO public.chat_groups (
    created_at,
    updated_at,
    category,
    description,
    is_frozen,
    is_private,
    name,
    tags,
    lead_doctor_id
)
SELECT
    legacy_group.created_at,
    legacy_group.updated_at,
    legacy_group.category,
    legacy_group.description,
    FALSE,
    legacy_group.is_private,
    legacy_group.name,
    legacy_group.tags,
    legacy_group.lead_doctor_id
FROM public.community_groups legacy_group
WHERE (
    EXISTS (
        SELECT 1
        FROM public.user_group_memberships membership
        WHERE membership.community_group_id = legacy_group.id
    )
    OR EXISTS (
        SELECT 1
        FROM public.group_posts post
        WHERE post.community_group_id = legacy_group.id
    )
)
AND NOT EXISTS (
    SELECT 1
    FROM public.chat_groups canonical_group
    WHERE canonical_group.name = legacy_group.name
);

ALTER TABLE public.user_group_memberships
    DROP CONSTRAINT fk2jhd8g16lswoxo7thx1ydi4y4;

ALTER TABLE public.group_posts
    DROP CONSTRAINT fkk3tcgfix2g839h9d88325rbdo;

-- The unique group name is the existing application identity used by the QA
-- seeder. Repoint legacy references to the matching canonical row.
UPDATE public.user_group_memberships membership
SET community_group_id = canonical_group.id
FROM public.community_groups legacy_group
JOIN public.chat_groups canonical_group
    ON canonical_group.name = legacy_group.name
WHERE membership.community_group_id = legacy_group.id
  AND membership.community_group_id <> canonical_group.id;

UPDATE public.group_posts post
SET community_group_id = canonical_group.id
FROM public.community_groups legacy_group
JOIN public.chat_groups canonical_group
    ON canonical_group.name = legacy_group.name
WHERE post.community_group_id = legacy_group.id
  AND post.community_group_id <> canonical_group.id;

ALTER TABLE public.user_group_memberships
    ADD CONSTRAINT fk_user_group_memberships_chat_group
    FOREIGN KEY (community_group_id) REFERENCES public.chat_groups (id);

ALTER TABLE public.group_posts
    ADD CONSTRAINT fk_group_posts_chat_group
    FOREIGN KEY (community_group_id) REFERENCES public.chat_groups (id);
