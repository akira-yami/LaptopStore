LOCK TABLE addresses IN SHARE ROW EXCLUSIVE MODE;

-- Keep the newest address when legacy data has multiple defaults for a user.
WITH ranked_defaults AS (
    SELECT id, ROW_NUMBER() OVER (PARTITION BY user_id ORDER BY created_at DESC, id DESC) AS position
    FROM addresses
    WHERE is_default
)
UPDATE addresses
SET is_default = FALSE
FROM ranked_defaults
WHERE addresses.id = ranked_defaults.id
  AND ranked_defaults.position > 1;

CREATE UNIQUE INDEX ux_addresses_default_per_user ON addresses (user_id) WHERE is_default;
