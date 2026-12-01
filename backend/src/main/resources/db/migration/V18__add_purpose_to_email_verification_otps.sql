ALTER TABLE email_verification_otps
    ADD COLUMN IF NOT EXISTS purpose VARCHAR(32) NOT NULL DEFAULT 'EMAIL_BIND';

ALTER TABLE email_verification_otps
    DROP CONSTRAINT IF EXISTS email_verification_otps_user_id_key;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'uq_email_verification_otps_user_purpose'
    ) THEN
        ALTER TABLE email_verification_otps
            ADD CONSTRAINT uq_email_verification_otps_user_purpose UNIQUE (user_id, purpose);
    END IF;
END $$;
