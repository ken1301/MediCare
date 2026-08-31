ALTER TABLE family_invitations
    ADD COLUMN expires_at timestamptz;

UPDATE family_invitations
   SET expires_at = created_at + INTERVAL '7 days'
 WHERE expires_at IS NULL;

ALTER TABLE family_invitations
    ALTER COLUMN expires_at SET NOT NULL;

ALTER TABLE family_invitations
    DROP CONSTRAINT IF EXISTS family_invitations_status_check;

ALTER TABLE family_invitations
    ADD CONSTRAINT family_invitations_status_check
    CHECK (status IN ('PENDING', 'ACCEPTED', 'REJECTED', 'CANCELLED', 'EXPIRED'));

CREATE INDEX idx_family_invitations_status_expiry
    ON family_invitations(status, expires_at);