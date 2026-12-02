ALTER TABLE refresh_tokens
    ADD COLUMN google_login BOOLEAN NOT NULL DEFAULT FALSE;

-- Existing sessions only have the account's original provider as a fallback.
UPDATE refresh_tokens AS token
SET google_login = TRUE
FROM users AS account
WHERE account.id = token.user_id
  AND account.auth_provider = 'GOOGLE'
  AND token.used_at IS NULL
  AND token.revoked_at IS NULL
  AND token.expires_at > CURRENT_TIMESTAMP;
