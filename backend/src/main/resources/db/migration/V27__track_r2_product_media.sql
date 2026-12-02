ALTER TABLE product_media
    ALTER COLUMN content DROP NOT NULL,
    ADD COLUMN storage_key VARCHAR(255) UNIQUE,
    ADD COLUMN staged_for_r2 BOOLEAN NOT NULL DEFAULT FALSE,
    ADD CONSTRAINT chk_product_media_storage CHECK (
        (storage_key IS NULL AND content IS NOT NULL)
        OR (storage_key IS NOT NULL AND content IS NULL AND NOT staged_for_r2)
    );

CREATE INDEX idx_product_media_r2_drafts ON product_media (created_at)
    WHERE staged_for_r2;
