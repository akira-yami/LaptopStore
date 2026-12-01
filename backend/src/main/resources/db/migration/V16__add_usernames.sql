ALTER TABLE users ADD COLUMN username VARCHAR(40);

WITH candidates AS (
    SELECT id, email,
           LEFT(REGEXP_REPLACE(LOWER(SPLIT_PART(email, '@', 1) COLLATE "C"), '[^a-z0-9._-]', '_', 'g'), 40) AS candidate
    FROM users
), ranked AS (
    SELECT id, candidate, ROW_NUMBER() OVER (
        PARTITION BY candidate ORDER BY (LOWER(email) = 'kietadmin@gmail.com') DESC, id
    ) AS candidate_rank
    FROM candidates
)
UPDATE users AS u
SET username = CASE
    WHEN ranked.candidate_rank = 1 AND ranked.candidate COLLATE "C" ~ '^[a-z0-9][a-z0-9._-]{2,39}$'
        THEN ranked.candidate
    ELSE '_u' || u.id
END
FROM ranked
WHERE ranked.id = u.id;

ALTER TABLE users
    ALTER COLUMN username SET NOT NULL,
    ALTER COLUMN email DROP NOT NULL,
    ADD CONSTRAINT uq_users_username UNIQUE (username),
    ADD CONSTRAINT ck_users_username CHECK (username COLLATE "C" ~ '^[a-z0-9_][a-z0-9._-]{2,39}$');
