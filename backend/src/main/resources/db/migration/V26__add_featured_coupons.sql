ALTER TABLE coupons
    ADD COLUMN featured BOOLEAN NOT NULL DEFAULT FALSE,
    ADD CONSTRAINT chk_coupons_featured_public CHECK (NOT featured OR owner_user_id IS NULL);
