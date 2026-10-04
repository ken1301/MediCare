-- Google-authenticated users do not own a local password. Keep the database
-- invariant for LOCAL (and legacy null-provider) accounts while allowing
-- passwordless GOOGLE accounts to be persisted.
ALTER TABLE users
    ALTER COLUMN password_hash DROP NOT NULL;

ALTER TABLE users
    DROP CONSTRAINT IF EXISTS ck_users_local_password_required;

ALTER TABLE users
    ADD CONSTRAINT ck_users_local_password_required
        CHECK (
            COALESCE(auth_provider, 'LOCAL') <> 'LOCAL'
            OR password_hash IS NOT NULL
        );
