DO $$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM users
        GROUP BY lower(btrim(email))
        HAVING count(*) > 1
    ) THEN
        RAISE EXCEPTION 'Cannot canonicalize users.email: case-insensitive duplicates exist';
    END IF;
END $$;

UPDATE users
SET email = lower(btrim(email))
WHERE email <> lower(btrim(email));

ALTER TABLE users
    ADD CONSTRAINT ck_users_email_canonical
    CHECK (email = lower(btrim(email)));
