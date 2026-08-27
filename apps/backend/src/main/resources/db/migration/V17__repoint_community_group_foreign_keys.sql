-- The active JPA model stores community groups in chat_groups. The baseline
-- accidentally kept two foreign keys pointed at a retired table. Preserve
-- unambiguous legacy references before correcting them.

DO $$
BEGIN
    IF to_regclass('public.chat_groups') IS NULL THEN
        RAISE EXCEPTION 'Canonical table public.chat_groups does not exist';
    END IF;
    IF to_regclass('public.user_group_memberships') IS NULL
       OR to_regclass('public.group_posts') IS NULL THEN
        RAISE EXCEPTION 'Canonical group reference tables do not exist';
    END IF;
    IF NOT EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = 'public' AND table_name = 'chat_groups' AND column_name = 'id'
    ) OR NOT EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = 'public' AND table_name = 'user_group_memberships' AND column_name = 'community_group_id'
    ) OR NOT EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = 'public' AND table_name = 'group_posts' AND column_name = 'community_group_id'
    ) THEN
        RAISE EXCEPTION 'Canonical group reference columns do not exist';
    END IF;
END $$;

DO $$
BEGIN
    IF to_regclass('public.community_groups') IS NOT NULL THEN
        LOCK TABLE public.community_groups,
            public.chat_groups,
            public.user_group_memberships,
            public.group_posts
            IN SHARE ROW EXCLUSIVE MODE;

        -- A shared ID with different names is ambiguous and must be reviewed.
        IF EXISTS (
            SELECT 1
            FROM (
                SELECT community_group_id FROM public.user_group_memberships
                UNION
                SELECT community_group_id FROM public.group_posts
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

        INSERT INTO public.chat_groups (
            created_at, updated_at, category, description, is_frozen,
            is_private, name, tags, lead_doctor_id
        )
        SELECT
            legacy_group.created_at, legacy_group.updated_at, legacy_group.category,
            legacy_group.description, FALSE, legacy_group.is_private,
            legacy_group.name, legacy_group.tags, legacy_group.lead_doctor_id
        FROM public.community_groups legacy_group
        WHERE (
            EXISTS (
                SELECT 1 FROM public.user_group_memberships membership
                WHERE membership.community_group_id = legacy_group.id
            ) OR EXISTS (
                SELECT 1 FROM public.group_posts post
                WHERE post.community_group_id = legacy_group.id
            )
        )
        AND NOT EXISTS (
            SELECT 1 FROM public.chat_groups canonical_group
            WHERE canonical_group.name = legacy_group.name
        );

        ALTER TABLE public.user_group_memberships
            DROP CONSTRAINT fk2jhd8g16lswoxo7thx1ydi4y4;
        ALTER TABLE public.group_posts
            DROP CONSTRAINT fkk3tcgfix2g839h9d88325rbdo;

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
    ELSE
        IF EXISTS (
            SELECT 1
            FROM public.user_group_memberships membership
            LEFT JOIN public.chat_groups canonical_group
                ON canonical_group.id = membership.community_group_id
            WHERE canonical_group.id IS NULL
        ) OR EXISTS (
            SELECT 1
            FROM public.group_posts post
            LEFT JOIN public.chat_groups canonical_group
                ON canonical_group.id = post.community_group_id
            WHERE canonical_group.id IS NULL
        ) THEN
            RAISE EXCEPTION
                'Orphaned community group references detected; reconcile them before migration';
        END IF;
    END IF;
END $$;

-- Reconcile canonical foreign keys exactly once in both schema states.
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM pg_constraint constraint_row
        JOIN pg_attribute source_column
            ON source_column.attrelid = constraint_row.conrelid
           AND source_column.attnum = ANY (constraint_row.conkey)
        WHERE constraint_row.contype = 'f'
          AND constraint_row.conrelid = 'public.user_group_memberships'::regclass
          AND constraint_row.confrelid = 'public.chat_groups'::regclass
          AND source_column.attname = 'community_group_id'
    ) THEN
        ALTER TABLE public.user_group_memberships
            ADD CONSTRAINT fk_user_group_memberships_chat_group
            FOREIGN KEY (community_group_id) REFERENCES public.chat_groups (id);
    END IF;

    IF NOT EXISTS (
        SELECT 1
        FROM pg_constraint constraint_row
        JOIN pg_attribute source_column
            ON source_column.attrelid = constraint_row.conrelid
           AND source_column.attnum = ANY (constraint_row.conkey)
        WHERE constraint_row.contype = 'f'
          AND constraint_row.conrelid = 'public.group_posts'::regclass
          AND constraint_row.confrelid = 'public.chat_groups'::regclass
          AND source_column.attname = 'community_group_id'
    ) THEN
        ALTER TABLE public.group_posts
            ADD CONSTRAINT fk_group_posts_chat_group
            FOREIGN KEY (community_group_id) REFERENCES public.chat_groups (id);
    END IF;
END $$;
