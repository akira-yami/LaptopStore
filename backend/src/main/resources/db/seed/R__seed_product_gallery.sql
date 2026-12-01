-- Demo catalog gallery, applied after R__seed_demo_catalog.sql.
-- Only replaces the known flat seed cover. Custom product imagery stays intact.
CREATE TEMP TABLE seed_product_gallery (
    seed_id TEXT, product_name TEXT, cover TEXT, view_two TEXT, view_three TEXT
) ON COMMIT DROP;

INSERT INTO seed_product_gallery VALUES
    ('01', 'Dell Inspiron 14 5430', '/uploads/products/dell-inspiron-14-5430/cover.webp', '/uploads/products/dell-inspiron-14-5430/view-02.webp', '/uploads/products/dell-inspiron-14-5430/view-03.webp'),
    ('02', 'Dell Latitude 5440', '/uploads/products/dell-latitude-5440/cover.webp', '/uploads/products/dell-latitude-5440/view-02.webp', '/uploads/products/dell-latitude-5440/view-03.webp'),
    ('03', 'Dell G15 5530', '/uploads/products/dell-g15-5530/cover.webp', '/uploads/products/dell-g15-5530/view-02.webp', '/uploads/products/dell-g15-5530/view-03.webp'),
    ('04', 'Dell XPS 15 9530', '/uploads/products/dell-xps-15-9530/cover.webp', '/uploads/products/dell-xps-15-9530/view-02.webp', '/uploads/products/dell-xps-15-9530/view-03.webp'),
    ('05', 'Dell Vostro 14 3430', '/uploads/products/dell-vostro-14-3430/cover.webp', '/uploads/products/dell-vostro-14-3430/view-02.webp', '/uploads/products/dell-vostro-14-3430/view-03.webp'),
    ('06', 'HP Pavilion 14', '/uploads/products/hp-pavilion-14/cover.webp', '/uploads/products/hp-pavilion-14/view-02.webp', '/uploads/products/hp-pavilion-14/view-03.webp'),
    ('07', 'HP ProBook 440 G10', '/uploads/products/hp-probook-440-g10/cover.webp', '/uploads/products/hp-probook-440-g10/view-02.webp', '/uploads/products/hp-probook-440-g10/view-03.webp'),
    ('08', 'HP Victus 16', '/uploads/products/hp-victus-16/cover.webp', '/uploads/products/hp-victus-16/view-02.webp', '/uploads/products/hp-victus-16/view-03.webp'),
    ('09', 'HP Envy 16', '/uploads/products/hp-envy-16/cover.webp', '/uploads/products/hp-envy-16/view-02.webp', '/uploads/products/hp-envy-16/view-03.webp'),
    ('10', 'HP Laptop 15s', '/uploads/products/hp-laptop-15s/cover.webp', '/uploads/products/hp-laptop-15s/view-02.webp', '/uploads/products/hp-laptop-15s/view-03.webp'),
    ('11', 'Lenovo ThinkPad E14 Gen 5', '/uploads/products/lenovo-thinkpad-e14-gen-5/cover.webp', '/uploads/products/lenovo-thinkpad-e14-gen-5/view-02.webp', '/uploads/products/lenovo-thinkpad-e14-gen-5/view-03.webp'),
    ('12', 'Lenovo IdeaPad Slim 5 14', '/uploads/products/lenovo-ideapad-slim-5-14/cover.webp', '/uploads/products/lenovo-ideapad-slim-5-14/view-02.webp', '/uploads/products/lenovo-ideapad-slim-5-14/view-03.webp'),
    ('13', 'Lenovo LOQ 15', '/uploads/products/lenovo-loq-15/cover.webp', '/uploads/products/lenovo-loq-15/view-02.webp', '/uploads/products/lenovo-loq-15/view-03.webp'),
    ('14', 'Lenovo Legion 5 16', '/uploads/products/lenovo-legion-5-16/cover.webp', '/uploads/products/lenovo-legion-5-16/view-02.webp', '/uploads/products/lenovo-legion-5-16/view-03.webp'),
    ('15', 'Lenovo Yoga Pro 7', '/uploads/products/lenovo-yoga-pro-7/cover.webp', '/uploads/products/lenovo-yoga-pro-7/view-02.webp', '/uploads/products/lenovo-yoga-pro-7/view-03.webp'),
    ('16', 'ASUS Vivobook 15 OLED', '/uploads/products/asus-vivobook-15-oled/cover.webp', '/uploads/products/asus-vivobook-15-oled/view-02.webp', '/uploads/products/asus-vivobook-15-oled/view-03.webp'),
    ('17', 'ASUS Zenbook 14 OLED', '/uploads/products/asus-zenbook-14-oled/cover.webp', '/uploads/products/asus-zenbook-14-oled/view-02.webp', '/uploads/products/asus-zenbook-14-oled/view-03.webp'),
    ('18', 'ASUS TUF Gaming A15', '/uploads/products/asus-tuf-gaming-a15/cover.webp', '/uploads/products/asus-tuf-gaming-a15/view-02.webp', '/uploads/products/asus-tuf-gaming-a15/view-03.webp'),
    ('19', 'ASUS ROG Strix G16', '/uploads/products/asus-rog-strix-g16/cover.webp', '/uploads/products/asus-rog-strix-g16/view-02.webp', '/uploads/products/asus-rog-strix-g16/view-03.webp'),
    ('20', 'ASUS ProArt Studiobook 16', '/uploads/products/asus-proart-studiobook-16/cover.webp', '/uploads/products/asus-proart-studiobook-16/view-02.webp', '/uploads/products/asus-proart-studiobook-16/view-03.webp'),
    ('21', 'Acer Aspire 5 15', '/uploads/products/acer-aspire-5-15/cover.webp', '/uploads/products/acer-aspire-5-15/view-02.webp', '/uploads/products/acer-aspire-5-15/view-03.webp'),
    ('22', 'Acer Swift Go 14 OLED', '/uploads/products/acer-swift-go-14-oled/cover.webp', '/uploads/products/acer-swift-go-14-oled/view-02.webp', '/uploads/products/acer-swift-go-14-oled/view-03.webp'),
    ('23', 'Acer Nitro V 15', '/uploads/products/acer-nitro-v-15/cover.webp', '/uploads/products/acer-nitro-v-15/view-02.webp', '/uploads/products/acer-nitro-v-15/view-03.webp'),
    ('24', 'Acer Predator Helios Neo 16', '/uploads/products/acer-predator-helios-neo-16/cover.webp', '/uploads/products/acer-predator-helios-neo-16/view-02.webp', '/uploads/products/acer-predator-helios-neo-16/view-03.webp'),
    ('25', 'Acer TravelMate P2', '/uploads/products/acer-travelmate-p2/cover.webp', '/uploads/products/acer-travelmate-p2/view-02.webp', '/uploads/products/acer-travelmate-p2/view-03.webp'),
    ('26', 'MacBook Air 13 M2', '/uploads/products/macbook-air-13-m2/cover.webp', '/uploads/products/macbook-air-13-m2/view-02.webp', '/uploads/products/macbook-air-13-m2/view-03.webp'),
    ('27', 'MacBook Air 15 M3', '/uploads/products/macbook-air-15-m3/cover.webp', '/uploads/products/macbook-air-15-m3/view-02.webp', '/uploads/products/macbook-air-15-m3/view-03.webp'),
    ('28', 'MacBook Pro 14 M3 Pro', '/uploads/products/macbook-pro-14-m3-pro/cover.webp', '/uploads/products/macbook-pro-14-m3-pro/view-02.webp', '/uploads/products/macbook-pro-14-m3-pro/view-03.webp'),
    ('29', 'MacBook Pro 16 M3 Pro', '/uploads/products/macbook-pro-16-m3-pro/cover.webp', '/uploads/products/macbook-pro-16-m3-pro/view-02.webp', '/uploads/products/macbook-pro-16-m3-pro/view-03.webp'),
    ('30', 'MacBook Air 13 M3', '/uploads/products/macbook-air-13-m3/cover.webp', '/uploads/products/macbook-air-13-m3/view-02.webp', '/uploads/products/macbook-air-13-m3/view-03.webp');

UPDATE product_images image
SET image_url = gallery.cover
FROM products product
JOIN seed_product_gallery gallery ON gallery.product_name = product.name
WHERE image.product_id = product.id
  AND image.image_url ~ ('^/uploads/products/product-' || gallery.seed_id || '[.](jpg|jpeg|png|webp)$')
  AND NOT EXISTS (
      SELECT 1 FROM product_images existing
      WHERE existing.product_id = product.id AND existing.image_url = gallery.cover
  );

INSERT INTO product_images (product_id, image_url, is_primary)
SELECT product.id, angle.image_url, false
FROM products product
JOIN seed_product_gallery gallery ON gallery.product_name = product.name
CROSS JOIN LATERAL (VALUES (gallery.view_two), (gallery.view_three)) angle(image_url)
WHERE EXISTS (
    SELECT 1 FROM product_images cover
    WHERE cover.product_id = product.id AND cover.image_url = gallery.cover
)
AND NOT EXISTS (
    SELECT 1 FROM product_images existing
    WHERE existing.product_id = product.id AND existing.image_url = angle.image_url
);
