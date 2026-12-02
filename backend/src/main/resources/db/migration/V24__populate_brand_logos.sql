-- Bổ sung logo chính thức (Simple Icons SVG CDN) cho các thương hiệu laptop hiện có chưa có logo_url.
UPDATE brands
SET logo_url = CASE lower(btrim(name))
    WHEN 'apple' THEN 'https://cdn.simpleicons.org/apple'
    WHEN 'asus' THEN 'https://cdn.simpleicons.org/asus'
    WHEN 'dell' THEN 'https://cdn.simpleicons.org/dell'
    WHEN 'hp' THEN 'https://cdn.simpleicons.org/hp'
    WHEN 'lenovo' THEN 'https://cdn.simpleicons.org/lenovo'
    WHEN 'acer' THEN 'https://cdn.simpleicons.org/acer'
    WHEN 'msi' THEN 'https://cdn.simpleicons.org/msi'
    WHEN 'lg' THEN 'https://cdn.simpleicons.org/lg'
    WHEN 'gigabyte' THEN 'https://cdn.simpleicons.org/gigabyte'
    WHEN 'samsung' THEN 'https://cdn.simpleicons.org/samsung'
    WHEN 'razer' THEN 'https://cdn.simpleicons.org/razer'
    WHEN 'microsoft' THEN 'https://cdn.simpleicons.org/microsoft'
    ELSE logo_url
END,
    updated_at = CURRENT_TIMESTAMP
WHERE (logo_url IS NULL OR btrim(logo_url) = '')
  AND lower(btrim(name)) IN (
      'apple', 'asus', 'dell', 'hp', 'lenovo', 'acer', 'msi',
      'lg', 'gigabyte', 'samsung', 'razer', 'microsoft'
  );
