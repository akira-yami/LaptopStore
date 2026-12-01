-- Smart Search (pg_trgm) + Spring AI PgVector store schema.
CREATE EXTENSION IF NOT EXISTS pg_trgm;

CREATE INDEX IF NOT EXISTS idx_products_name_trgm
    ON products USING gin (lower(name) gin_trgm_ops);

CREATE INDEX IF NOT EXISTS idx_order_status_history_delivered_at
    ON order_status_history (changed_at)
    WHERE to_status = 'DELIVERED';

DO $$
BEGIN
    CREATE EXTENSION IF NOT EXISTS vector;
    CREATE TABLE IF NOT EXISTS vector_store (
        id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
        content TEXT,
        metadata JSON,
        embedding vector(3072)
    );
EXCEPTION
    WHEN undefined_file OR feature_not_supported OR insufficient_privilege THEN
        RAISE NOTICE 'pgvector extension is unavailable on this PostgreSQL instance; skipping vector_store creation.';
END $$;
