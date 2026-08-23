ALTER TABLE media_files
    ADD COLUMN IF NOT EXISTS cleanup_attempts INTEGER NOT NULL DEFAULT 0;

ALTER TABLE media_files
    ADD COLUMN IF NOT EXISTS cleanup_last_attempt_at TIMESTAMPTZ;

ALTER TABLE doctor_verifications
    ADD COLUMN IF NOT EXISTS cleanup_attempts INTEGER NOT NULL DEFAULT 0;

ALTER TABLE doctor_verifications
    ADD COLUMN IF NOT EXISTS cleanup_last_attempt_at TIMESTAMPTZ;

CREATE INDEX IF NOT EXISTS idx_media_files_cleanup_retry
    ON media_files (status, cleanup_attempts, cleanup_last_attempt_at, id);

CREATE INDEX IF NOT EXISTS idx_doctor_verifications_cleanup_retry
    ON doctor_verifications (status, cleanup_attempts, cleanup_last_attempt_at, updated_at, id);