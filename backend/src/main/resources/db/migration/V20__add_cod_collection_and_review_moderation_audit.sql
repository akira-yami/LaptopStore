ALTER TABLE payments
    ADD COLUMN collected_by_user_id BIGINT REFERENCES users(id),
    ADD COLUMN collected_at TIMESTAMPTZ;

ALTER TABLE reviews
    ADD COLUMN moderated_by_user_id BIGINT REFERENCES users(id),
    ADD COLUMN moderated_at TIMESTAMPTZ,
    ADD COLUMN moderation_note VARCHAR(500);
