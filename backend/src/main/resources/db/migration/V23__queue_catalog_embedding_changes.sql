CREATE TABLE ai_catalog_embedding_jobs (
    product_id BIGINT PRIMARY KEY,
    revision UUID NOT NULL DEFAULT gen_random_uuid(),
    failed_attempts INTEGER NOT NULL DEFAULT 0,
    available_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_ai_catalog_embedding_jobs_due
    ON ai_catalog_embedding_jobs (available_at, product_id);

CREATE FUNCTION ai_enqueue_catalog_embedding(id BIGINT) RETURNS VOID
LANGUAGE sql AS $$
    INSERT INTO ai_catalog_embedding_jobs (product_id) VALUES (id)
    ON CONFLICT (product_id) DO UPDATE
        SET revision = EXCLUDED.revision, failed_attempts = 0, available_at = EXCLUDED.available_at;
$$;

CREATE FUNCTION ai_capture_product_change() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'DELETE' THEN
        PERFORM ai_enqueue_catalog_embedding(OLD.id);
    ELSE
        PERFORM ai_enqueue_catalog_embedding(NEW.id);
    END IF;
    RETURN NULL;
END;
$$;

CREATE TRIGGER ai_product_insert_or_delete
    AFTER INSERT OR DELETE ON products
    FOR EACH ROW EXECUTE FUNCTION ai_capture_product_change();

CREATE TRIGGER ai_product_changed
    AFTER UPDATE ON products FOR EACH ROW
    WHEN ((OLD.name, OLD.description, OLD.brand_id, OLD.category_id, OLD.active, OLD.status)
           IS DISTINCT FROM
          (NEW.name, NEW.description, NEW.brand_id, NEW.category_id, NEW.active, NEW.status))
    EXECUTE FUNCTION ai_capture_product_change();

CREATE FUNCTION ai_capture_product_child_change() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'DELETE' THEN
        PERFORM ai_enqueue_catalog_embedding(OLD.product_id);
    ELSE
        PERFORM ai_enqueue_catalog_embedding(NEW.product_id);
        IF TG_OP = 'UPDATE' AND OLD.product_id IS DISTINCT FROM NEW.product_id THEN
            PERFORM ai_enqueue_catalog_embedding(OLD.product_id);
        END IF;
    END IF;
    RETURN NULL;
END;
$$;

CREATE TRIGGER ai_variant_insert_or_delete
    AFTER INSERT OR DELETE ON product_variants
    FOR EACH ROW EXECUTE FUNCTION ai_capture_product_child_change();

CREATE TRIGGER ai_variant_changed
    AFTER UPDATE ON product_variants FOR EACH ROW
    WHEN ((OLD.product_id, OLD.sku, OLD.ram, OLD.storage, OLD.color, OLD.active, OLD.status)
           IS DISTINCT FROM
          (NEW.product_id, NEW.sku, NEW.ram, NEW.storage, NEW.color, NEW.active, NEW.status))
    EXECUTE FUNCTION ai_capture_product_child_change();

CREATE TRIGGER ai_spec_changed
    AFTER INSERT OR UPDATE OR DELETE ON product_specifications
    FOR EACH ROW EXECUTE FUNCTION ai_capture_product_child_change();

CREATE FUNCTION ai_capture_catalog_parent_change() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    IF TG_TABLE_NAME = 'brands' THEN
        PERFORM ai_enqueue_catalog_embedding(p.id) FROM products p WHERE p.brand_id = NEW.id ORDER BY p.id;
    ELSE
        PERFORM ai_enqueue_catalog_embedding(p.id) FROM products p WHERE p.category_id = NEW.id ORDER BY p.id;
    END IF;
    RETURN NULL;
END;
$$;

CREATE TRIGGER ai_brand_changed AFTER UPDATE ON brands FOR EACH ROW
    WHEN ((OLD.name, OLD.active) IS DISTINCT FROM (NEW.name, NEW.active))
    EXECUTE FUNCTION ai_capture_catalog_parent_change();

CREATE TRIGGER ai_category_changed AFTER UPDATE ON categories FOR EACH ROW
    WHEN ((OLD.name, OLD.active) IS DISTINCT FROM (NEW.name, NEW.active))
    EXECUTE FUNCTION ai_capture_catalog_parent_change();

-- Rebuild existing documents once so they use the same format as newly indexed catalog entries.
INSERT INTO ai_catalog_embedding_jobs (product_id) SELECT id FROM products;
