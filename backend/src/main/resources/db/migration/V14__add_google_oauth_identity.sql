-- Google OAuth2 identity columns on users table.
ALTER TABLE users
    ADD COLUMN IF NOT EXISTS auth_provider VARCHAR(30) NOT NULL DEFAULT 'LOCAL',
    ADD COLUMN IF NOT EXISTS google_subject VARCHAR(255);

CREATE UNIQUE INDEX IF NOT EXISTS idx_users_google_subject
    ON users (google_subject) WHERE google_subject IS NOT NULL;
