-- 20 mẫu laptop và 31 biến thể đã đối chiếu với trang sản phẩm theo từng SKU.
-- Giá tham khảo tại Việt Nam ngày 01/12/2026, đơn vị VND. Ảnh từ thư viện ảnh theo mã máy.
-- Chạy trong một transaction (Flyway seed hoặc psql -1 -v ON_ERROR_STOP=1).
-- Số lượng bên dưới là tồn khởi tạo cho dữ liệu mẫu. Mỗi SKU được ghi một bút toán nhập kho.

CREATE TEMP TABLE verified_laptop_seed (
    media_key         TEXT PRIMARY KEY,
    name              TEXT NOT NULL UNIQUE,
    brand             TEXT NOT NULL,
    category          TEXT NOT NULL,
    description       TEXT NOT NULL,
    cpu               TEXT NOT NULL,
    gpu               TEXT NOT NULL,
    screen_size       TEXT NOT NULL,
    screen_resolution TEXT NOT NULL,
    refresh_rate      TEXT NOT NULL,
    battery           TEXT NOT NULL,
    weight            TEXT NOT NULL,
    os                TEXT NOT NULL,
    image_count       INTEGER NOT NULL CHECK (image_count >= 1)
) ON COMMIT DROP;

INSERT INTO verified_laptop_seed VALUES
    -- https://fptshop.com.vn/may-tinh-xach-tay/acer-aspire-go-15-ai-ag15-52p-52wt
    ('acer-aspire-go-15-ai-ag15-52p-52wt', 'Acer Aspire Go 15 AI AG15-52P-52WT', 'Acer', 'Văn phòng', 'Màn hình 15,6 inch chống chói và RAM DDR5 16 GB phù hợp để làm tài liệu, học trực tuyến và dùng bảng tính. Hai cổng USB-C và HDMI hỗ trợ kết nối thiết bị ngoại vi.', 'Intel Core Ultra 5 115U', 'Intel Graphics', '15.6 inch', '1920 x 1080 IPS', '60 Hz', '50 Wh', '1.59 kg', 'Windows 11 Home Single Language', 3),
    -- https://fptshop.com.vn/may-tinh-xach-tay/acer-gaming-aspire-7-a715-59g-59rd-core-5-210h
    ('acer-gaming-aspire-7-a715-59g-59rd-core-5-210h', 'Acer Gaming Aspire 7 A715-59G-59RD Core 5-210H', 'Acer', 'Gaming', 'GeForce RTX 3050 4 GB kết hợp màn hình Full HD 144 Hz cho game ở độ phân giải 1080p. RAM 16 GB và SSD 512 GB là cấu hình xuất xưởng của mã 59RD.', 'Intel Core 5 210H', 'NVIDIA GeForce RTX 3050 4GB', '15.6 inch', '1920 x 1080 IPS', '144 Hz', '54.8 Wh', '2.1 kg', 'Windows 11 Home Single Language', 3),
    -- https://fptshop.com.vn/may-tinh-xach-tay/acer-nitro-propanel-gaming-anv15-52-50rb-core-5-210h
    ('acer-nitro-propanel-gaming-anv15-52-50rb-core-5-210h', 'Acer Nitro ProPanel Gaming ANV15-52-50RB Core 5-210H', 'Acer', 'Gaming', 'Màn hình Full HD 180 Hz hỗ trợ các trò chơi có chuyển động nhanh. GeForce RTX 4050 6 GB cũng có thể tăng tốc các ứng dụng sáng tạo hỗ trợ GPU.', 'Intel Core 5 210H', 'NVIDIA GeForce RTX 4050 6GB GDDR6', '15.6 inch', '1920 x 1080 IPS', '180 Hz', '57 Wh', '2.1 kg', 'Windows 11 Home Single Language', 3),
    -- https://fptshop.com.vn/may-tinh-xach-tay/asus-expertbook-p3-g2-pm3406cha-ly0089w-r7-8840hs
    ('asus-expertbook-p3-g2-pm3406cha-ly0089w-r7-8840hs', 'ASUS ExpertBook P3 G2 PM3406CHA-LY0089W R7 8840HS', 'ASUS', 'Mỏng nhẹ', 'Màn hình 14 inch tỷ lệ 16:10 có thêm chỗ theo chiều dọc cho bảng tính và tài liệu. Máy nặng 1,33 kg và sử dụng đồ họa tích hợp Radeon 780M.', 'AMD Ryzen 7 8840HS', 'AMD Radeon 780M Graphics', '14 inch', '1920 x 1200 IPS', '60 Hz', '50 Wh', '1.33 kg', 'Windows 11 Home', 3),
    -- https://fptshop.com.vn/may-tinh-xach-tay/asus-vivobook-16-x1607ca-mb387w-ultra-5-225h
    -- Thông số bổ sung: https://www.thegioididong.com/laptop/asus-vivobook-16-x1607ca-ultra-5-225h-mb387w
    ('asus-vivobook-16-x1607ca-mb387w-ultra-5-225h', 'ASUS Vivobook 16 X1607CA-MB387W Ultra 5 225H', 'ASUS', 'Văn phòng', 'Màn hình 16 inch WUXGA thuận tiện để mở hai cửa sổ cạnh nhau. Core Ultra 5 225H và RAM 16 GB phù hợp với các ngày làm việc nhiều ứng dụng.', 'Intel Core Ultra 5 225H', 'Intel Graphics', '16 inch', '1920 x 1200 IPS', '60 Hz', '42 Wh', '1.88 kg', 'Windows 11 Home', 3),
    -- https://fptshop.com.vn/may-tinh-xach-tay/asus-vivobook-go-15-e1504fa-bq340w-r5-40
    ('asus-vivobook-go-15-e1504fa-bq340w-r5-40', 'ASUS Vivobook Go 15 E1504FA-BQ340W R5-40', 'ASUS', 'Văn phòng', 'Vivobook Go 15 có màn hình Full HD 15,6 inch và SSD 512 GB. Đây là cấu hình dành cho học tập, họp trực tuyến và xử lý tài liệu.', 'AMD Ryzen 5 40', 'AMD Radeon Graphics', '15.6 inch', '1920 x 1080 IPS', '60 Hz', '42 Wh', '1.63 kg', 'Windows 11 Home', 3),
    -- https://fptshop.com.vn/may-tinh-xach-tay/asus-vivobook-x1404va-eb355w-core-7-150u
    ('asus-vivobook-x1404va-eb355w-core-7-150u', 'ASUS Vivobook X1404VA-EB355W Core 7 150U', 'ASUS', 'Mỏng nhẹ', 'Máy 14 inch nặng 1,23 kg, dùng Core 7 150U với RAM 16 GB. Màn hình Full HD phù hợp để làm việc khi thường xuyên di chuyển.', 'Intel Core 7 150U', 'Intel Graphics', '14 inch', '1920 x 1080 IPS', '60 Hz', '42 Wh', '1.23 kg', 'Windows 11 Home', 3),
    -- https://fptshop.com.vn/may-tinh-xach-tay/dell-14-dc14250-core-5-120u-dc4c5386w
    -- Thông số bổ sung: https://www.thegioididong.com/laptop/dell-14-dc14250-core-5-120u-dc4c5386w
    ('dell-14-dc14250-core-5-120u-dc4c5386w', 'Dell 14 DC14250 Core 5 120U (DC4C5386W)', 'Dell', 'Mỏng nhẹ', 'Màn hình 14 inch 1920 × 1200 chống chói phù hợp để đọc tài liệu và viết mã. Cấu hình này đi kèm RAM 16 GB, SSD 512 GB và pin 54 Wh.', 'Intel Core 5 120U', 'Intel Graphics', '14 inch', '1920 x 1200 WVA', '60 Hz', '54 Wh', '1.67 kg', 'Windows 11 Home Single Language', 3),
    -- https://fptshop.com.vn/may-tinh-xach-tay/dell-15-dc15250-i5-1334u-884116652434-nk
    ('dell-15-dc15250-i5-1334u-884116652434-nk', 'Dell 15 DC15250 i5 1334U (884116652434 - NK)', 'Dell', 'Văn phòng', 'Màn hình cảm ứng Full HD 15,6 inch hỗ trợ thao tác trực tiếp. Cấu hình Core i5 với RAM 8 GB và SSD 512 GB phù hợp cho trình duyệt, tài liệu và học online.', 'Intel Core i5 1334U', 'Intel UHD Graphics', '15.6 inch', '1920 x 1080 IPS', '60 Hz', '41 Wh', '1.9 kg', 'Windows 11 Home', 3),
    -- https://fptshop.com.vn/may-tinh-xach-tay/hp-14-em0024au-ryzen-5-7520u-d0bg8pa
    -- Pin: https://www.hp.com/lk-en/products/laptops/product-details/product-specifications/2103584351
    ('hp-14-em0024au-ryzen-5-7520u-d0bg8pa', 'HP 14-em0024AU Ryzen 5-7520U (D0BG8PA)', 'HP', 'Mỏng nhẹ', 'Ryzen 5 7520U, RAM 16 GB và màn hình 14 inch Full HD đáp ứng các công việc học tập và văn phòng thường ngày. Máy nặng 1,4 kg.', 'AMD Ryzen 5 7520U', 'AMD Radeon 610M Graphics', '14 inch', '1920 x 1080', 'Hãng không công bố', '41 Wh', '1.4 kg', 'Windows 11 Home Single Language', 3),
    -- https://fptshop.com.vn/may-tinh-xach-tay/hp-15-fd1289tu-ultra-7-155h-c2cv8pa
    -- Thông số bổ sung: https://tuanthanh.vn/products/hp-15-fd1289tu-core-ultra-7-155h-16c-6p-8e-2lpe-22t-p-core-1-4-4-8ghz-e-core-0-9-3-8ghz-lpe-core-0-7-2-5ghz-24mb-16gb-ram-512gb-ssd-15-6-fhd-wc-3cell-wlan-ax-bt-win11-home-64-natural-silver-1y-wty
    ('hp-15-fd1289tu-ultra-7-155h-c2cv8pa', 'HP 15-fd1289TU Ultra 7-155H (C2CV8PA)', 'HP', 'Văn phòng', 'Core Ultra 7 155H cùng RAM 16 GB hỗ trợ chạy nhiều ứng dụng công việc. Màn hình IPS Full HD 15,6 inch có lớp chống chói.', 'Intel Core Ultra 7 155H', 'Intel Graphics', '15.6 inch', '1920 x 1080 IPS', '60 Hz', '41 Wh', '1.65 kg', 'Windows 11 Home Single Language', 3),
    -- https://fptshop.com.vn/may-tinh-xach-tay/hp-250r-g10-core-5-120u-c3sh7at
    -- Thông số bổ sung: https://h20195.www2.hp.com/v2/getpdf.aspx/c09074037.pdf
    ('hp-250r-g10-core-5-120u-c3sh7at', 'HP 250R G10 Core 5-120U (C3SH7AT)', 'HP', 'Văn phòng', 'Laptop 15,6 inch dành cho công việc văn phòng với Core 5 120U, RAM 16 GB và SSD 512 GB. Màn hình Full HD chống chói thuận tiện khi đặt máy trong phòng sáng.', 'Intel Core 5 120U', 'Intel Graphics', '15.6 inch', '1920 x 1080 IPS', '60 Hz', '41 Wh', '1.53 kg', 'Windows 11 Home Single Language', 3),
    -- https://fptshop.com.vn/may-tinh-xach-tay/hp-omnibook-5-ai-16-af1048tu-ultra-5-225u-bz7q9pa
    -- Thông số bổ sung: https://www.hp.com/vn-vi/products/laptops/product-details/2103166657
    -- Tần số quét: https://www.thegioididong.com/laptop/hp-omnibook-5-ai-16-af1048tu-ultra-5-225u-bz7q9pa
    ('hp-omnibook-5-ai-16-af1048tu-ultra-5-225u-bz7q9pa', 'HP OmniBook 5 AI 16-af1048TU Ultra 5-225U (BZ7Q9PA)', 'HP', 'Văn phòng', 'Màn hình IPS 16 inch tỷ lệ 16:10 phù hợp để làm việc với bảng tính hoặc nhiều cửa sổ. Máy dùng Core Ultra 5 225U và bộ nhớ 16 GB.', 'Intel Core Ultra 5 225U', 'Intel Graphics', '16 inch', '1920 x 1200 IPS', 'Hãng không công bố', '59 Wh', '1.734 kg', 'Windows 11 Home Single Language', 3),
    -- https://fptshop.com.vn/may-tinh-xach-tay/hp-omnibook-7-14-fr0033tu-ultra-5-225u-c1mn2pa
    -- Thông số bổ sung: https://www.hp.com/bd-en/products/laptops/product-details/product-specifications/2103206350
    ('hp-omnibook-7-14-fr0033tu-ultra-5-225u-c1mn2pa', 'HP OmniBook 7 14-fr0033TU Ultra 5-225U (C1MN2PA)', 'HP', 'Mỏng nhẹ', 'Màn hình WUXGA 14 inch, trọng lượng 1,41 kg và pin 68 Wh phù hợp với công việc phải mang máy đi thường xuyên. Máy sử dụng Core Ultra 5 225U.', 'Intel Core Ultra 5 225U', 'Intel Graphics', '14 inch', '1920 x 1200 IPS', '60 Hz', '68 Wh', '1.41 kg', 'Windows 11 Home Single Language', 3),
    -- https://fptshop.com.vn/may-tinh-xach-tay/lenovo-ideapad-slim-3-14iwc11-83rq002pvn
    -- Thông số bổ sung: https://psref.lenovo.com/syspool/Sys/PDF/IdeaPad/IdeaPad_Slim_3_14IWC11/IdeaPad_Slim_3_14IWC11_Spec.pdf
    ('lenovo-ideapad-slim-3-14iwc11-83rq002pvn', 'Lenovo IdeaPad Slim 3 14IWC11 (83RQ002PVN)', 'Lenovo', 'Mỏng nhẹ', 'IdeaPad Slim 3 có màn hình 14 inch tỷ lệ 16:10 và trọng lượng 1,39 kg. Bản 83RQ002PVN được trang bị RAM 8 GB và SSD 512 GB.', 'Intel Core 5 320', 'Intel Graphics', '14 inch', '1920 x 1200 IPS', '60 Hz', '50 Wh', '1.39 kg', 'Windows 11 Home Single Language', 3),
    -- https://fptshop.com.vn/may-tinh-xach-tay/lenovo-ideapad-slim-3-16iwc11-83rs002kvn
    -- Thông số bổ sung: https://psref.lenovo.com/Detail/IdeaPad_Slim_3_16IWC11?M=83RS002KVN
    ('lenovo-ideapad-slim-3-16iwc11-83rs002kvn', 'Lenovo IdeaPad Slim 3 16IWC11 (83RS002KVN)', 'Lenovo', 'Văn phòng', 'Tấm nền IPS 16 inch WUXGA cho thêm không gian xem bảng tính, slide và tài liệu. Bản 83RS002KVN có bộ xử lý Core 5 320, RAM 8 GB và pin 50 Wh.', 'Intel Core 5 320', 'Intel Graphics', '16 inch', '1920 x 1200 IPS', '60 Hz', '50 Wh', '1.68 kg', 'Windows 11 Home Single Language', 3),
    -- https://fptshop.com.vn/may-tinh-xach-tay/macbook-air-13-m5-2026-10cpu-8gpu-16gb-512gb
    -- Thông số bổ sung: https://support.apple.com/vi-vn/126320
    ('macbook-air-13-m5-2026-10cpu-8gpu-16gb-512gb', 'MacBook Air 13 M5 (GPU 8 lõi)', 'Apple', 'Mỏng nhẹ', 'MacBook Air 13,6 inch dùng M5, GPU 8 lõi và bộ nhớ hợp nhất 16 GB. Thiết kế không quạt và bốn màu vỏ phù hợp với người cần máy nhẹ để mang đi làm hoặc đi học.', 'Apple M5 10 lõi', 'GPU Apple 8 lõi', '13.6 inch', 'Liquid Retina 2560 x 1664', '60 Hz', '53.8 Wh', '1.23 kg', 'macOS', 6),
    -- https://fptshop.com.vn/may-tinh-xach-tay/macbook-neo-13-inch-8gb-256gb
    -- Thông số bổ sung: https://www.apple.com/vn/macbook-neo/specs/
    ('macbook-neo-13-inch-8gb-256gb', 'MacBook Neo 13', 'Apple', 'Mỏng nhẹ', 'MacBook Neo có màn hình 13 inch, Apple A18 Pro và bộ nhớ hợp nhất 8 GB. Chọn SSD 256 GB hoặc bản 512 GB có Touch ID. Cả hai dung lượng có bốn lựa chọn màu.', 'Apple A18 Pro 6 lõi', 'GPU Apple 5 lõi', '13 inch', 'Liquid Retina 2480 x 1506', '60 Hz', '36.5 Wh', '1.23 kg', 'macOS', 6),
    -- https://fptshop.com.vn/may-tinh-xach-tay/macbook-pro-14-m5-2026-10cpu-10gpu-16gb-1tb-96w
    -- Thông số bổ sung: https://support.apple.com/vi-vn/125405
    ('macbook-pro-14-m5-2026-10cpu-10gpu-16gb-1tb-96w', 'MacBook Pro 14 M5 (Sạc 96 W)', 'Apple', 'Đồ họa', 'MacBook Pro 14,2 inch kết hợp chip M5 và GPU 10 lõi với màn hình Liquid Retina XDR hỗ trợ ProMotion. Cấu hình 16 GB, SSD 1 TB đi kèm bộ sạc 96 W.', 'Apple M5 10 lõi', 'GPU Apple 10 lõi', '14.2 inch', 'Liquid Retina XDR 3024 x 1964', 'Lên đến 120 Hz', '72.4 Wh', '1.55 kg', 'macOS', 4),
    -- https://fptshop.com.vn/may-tinh-xach-tay/msi-modern-14-f1mg-432vn-core-5-120u
    -- Thông số bổ sung: https://www.msi.com/Business-Productivity/Modern-14-F1MX/Specification
    ('msi-modern-14-f1mg-432vn-core-5-120u', 'MSI Modern 14 F1MG-432VN Core 5-120U', 'MSI', 'Văn phòng', 'Modern 14 có màn hình Full HD 60 Hz và bộ xử lý Core 5 120U. Cấu hình RAM 16 GB, SSD 512 GB phù hợp với học tập và công việc văn phòng.', 'Intel Core 5 120U', 'Intel Graphics', '14 inch', '1920 x 1080 IPS', '60 Hz', '46.8 Wh', '1.5 kg', 'Windows 11 Home', 3);

CREATE TEMP TABLE verified_laptop_variant_seed (
    media_key     TEXT NOT NULL REFERENCES verified_laptop_seed (media_key),
    sku           TEXT PRIMARY KEY,
    ram           TEXT NOT NULL,
    storage       TEXT NOT NULL,
    color         TEXT NOT NULL,
    list_price    NUMERIC(19, 2) NOT NULL,
    selling_price NUMERIC(19, 2) NOT NULL CHECK (selling_price > 0 AND selling_price <= list_price),
    initial_quantity INTEGER NOT NULL CHECK (initial_quantity > 0)
) ON COMMIT DROP;

INSERT INTO verified_laptop_variant_seed VALUES
    -- https://fptshop.com.vn/may-tinh-xach-tay/acer-aspire-go-15-ai-ag15-52p-52wt?sku=00928037
    ('acer-aspire-go-15-ai-ag15-52p-52wt', 'FPT-00928037', '16GB', '512GB SSD', 'Bạc', 29990000, 21990000, 15),
    -- https://fptshop.com.vn/may-tinh-xach-tay/acer-gaming-aspire-7-a715-59g-59rd-core-5-210h?sku=00930069
    ('acer-gaming-aspire-7-a715-59g-59rd-core-5-210h', 'FPT-00930069', '16GB', '512GB SSD', 'Đen', 35990000, 25990000, 9),
    -- https://fptshop.com.vn/may-tinh-xach-tay/acer-nitro-propanel-gaming-anv15-52-50rb-core-5-210h?sku=00931628
    ('acer-nitro-propanel-gaming-anv15-52-50rb-core-5-210h', 'FPT-00931628', '16GB', '512GB SSD', 'Đen', 34990000, 32490000, 7),
    -- https://fptshop.com.vn/may-tinh-xach-tay/asus-expertbook-p3-g2-pm3406cha-ly0089w-r7-8840hs?sku=00929016
    ('asus-expertbook-p3-g2-pm3406cha-ly0089w-r7-8840hs', 'FPT-00929016', '16GB', '512GB SSD', 'Xám', 29990000, 25490000, 8),
    -- https://fptshop.com.vn/may-tinh-xach-tay/asus-vivobook-16-x1607ca-mb387w-ultra-5-225h?sku=00930030
    ('asus-vivobook-16-x1607ca-mb387w-ultra-5-225h', 'FPT-00930030', '16GB', '512GB SSD', 'Bạc', 33490000, 24990000, 12),
    -- https://fptshop.com.vn/may-tinh-xach-tay/asus-vivobook-go-15-e1504fa-bq340w-r5-40?sku=00927045
    ('asus-vivobook-go-15-e1504fa-bq340w-r5-40', 'FPT-00927045', '16GB', '512GB SSD', 'Bạc', 28490000, 21590000, 16),
    -- https://fptshop.com.vn/may-tinh-xach-tay/asus-vivobook-x1404va-eb355w-core-7-150u?sku=00924298
    ('asus-vivobook-x1404va-eb355w-core-7-150u', 'FPT-00924298', '16GB', '512GB SSD', 'Bạc', 25990000, 22990000, 13),
    -- https://fptshop.com.vn/may-tinh-xach-tay/dell-14-dc14250-core-5-120u-dc4c5386w?sku=00924497
    ('dell-14-dc14250-core-5-120u-dc4c5386w', 'FPT-00924497', '16GB', '512GB SSD', 'Bạc', 27990000, 25990000, 10),
    -- https://fptshop.com.vn/may-tinh-xach-tay/dell-15-dc15250-i5-1334u-884116652434-nk?sku=00929655
    ('dell-15-dc15250-i5-1334u-884116652434-nk', 'FPT-00929655', '8GB', '512GB SSD', 'Đen', 19990000, 18190000, 16),
    -- https://fptshop.com.vn/may-tinh-xach-tay/hp-14-em0024au-ryzen-5-7520u-d0bg8pa?sku=00926893
    ('hp-14-em0024au-ryzen-5-7520u-d0bg8pa', 'FPT-00926893', '16GB', '512GB SSD', 'Bạc', 23990000, 21090000, 14),
    -- https://fptshop.com.vn/may-tinh-xach-tay/hp-15-fd1289tu-ultra-7-155h-c2cv8pa?sku=00922844
    ('hp-15-fd1289tu-ultra-7-155h-c2cv8pa', 'FPT-00922844', '16GB', '512GB SSD', 'Bạc', 27590000, 25990000, 9),
    -- https://fptshop.com.vn/may-tinh-xach-tay/hp-250r-g10-core-5-120u-c3sh7at?sku=00922642
    ('hp-250r-g10-core-5-120u-c3sh7at', 'FPT-00922642', '16GB', '512GB SSD', 'Bạc', 26790000, 21290000, 16),
    -- https://fptshop.com.vn/may-tinh-xach-tay/hp-omnibook-5-ai-16-af1048tu-ultra-5-225u-bz7q9pa?sku=00920700
    ('hp-omnibook-5-ai-16-af1048tu-ultra-5-225u-bz7q9pa', 'FPT-00920700', '16GB', '512GB SSD', 'Bạc', 28990000, 26990000, 10),
    -- https://fptshop.com.vn/may-tinh-xach-tay/hp-omnibook-7-14-fr0033tu-ultra-5-225u-c1mn2pa?sku=00921488
    ('hp-omnibook-7-14-fr0033tu-ultra-5-225u-c1mn2pa', 'FPT-00921488', '16GB', '512GB SSD', 'Bạc', 28790000, 27990000, 8),
    -- https://fptshop.com.vn/may-tinh-xach-tay/lenovo-ideapad-slim-3-14iwc11-83rq002pvn?sku=00929657
    ('lenovo-ideapad-slim-3-14iwc11-83rq002pvn', 'FPT-00929657', '8GB', '512GB SSD', 'Xám', 23990000, 20090000, 14),
    -- https://fptshop.com.vn/may-tinh-xach-tay/lenovo-ideapad-slim-3-16iwc11-83rs002kvn?sku=00930377
    ('lenovo-ideapad-slim-3-16iwc11-83rs002kvn', 'FPT-00930377', '8GB', '512GB SSD', 'Xám', 24990000, 20190000, 14),
    -- https://fptshop.com.vn/may-tinh-xach-tay/macbook-air-13-m5-2026-10cpu-8gpu-16gb-512gb?sku=00926591
    ('macbook-air-13-m5-2026-10cpu-8gpu-16gb-512gb', 'FPT-00926591', '16GB', '512GB SSD', 'Xanh Da Trời', 35990000, 34890000, 8),
    -- https://fptshop.com.vn/may-tinh-xach-tay/macbook-air-13-m5-2026-10cpu-8gpu-16gb-512gb?sku=00926590
    ('macbook-air-13-m5-2026-10cpu-8gpu-16gb-512gb', 'FPT-00926590', '16GB', '512GB SSD', 'Đêm Xanh Thẳm', 35990000, 34890000, 8),
    -- https://fptshop.com.vn/may-tinh-xach-tay/macbook-air-13-m5-2026-10cpu-8gpu-16gb-512gb?sku=00926589
    ('macbook-air-13-m5-2026-10cpu-8gpu-16gb-512gb', 'FPT-00926589', '16GB', '512GB SSD', 'Ánh Sao', 35990000, 34890000, 6),
    -- https://fptshop.com.vn/may-tinh-xach-tay/macbook-air-13-m5-2026-10cpu-8gpu-16gb-512gb?sku=00926588
    ('macbook-air-13-m5-2026-10cpu-8gpu-16gb-512gb', 'FPT-00926588', '16GB', '512GB SSD', 'Bạc', 35990000, 34890000, 8),
    -- https://fptshop.com.vn/may-tinh-xach-tay/macbook-neo-13-inch-8gb-256gb?sku=00926643
    ('macbook-neo-13-inch-8gb-256gb', 'FPT-00926643', '8GB', '256GB SSD', 'Vàng Citrus', 19490000, 18790000, 8),
    -- https://fptshop.com.vn/may-tinh-xach-tay/macbook-neo-13-inch-8gb-256gb?sku=00926642
    ('macbook-neo-13-inch-8gb-256gb', 'FPT-00926642', '8GB', '256GB SSD', 'Hồng Phớt', 19490000, 18990000, 7),
    -- https://fptshop.com.vn/may-tinh-xach-tay/macbook-neo-13-inch-8gb-256gb?sku=00926644
    ('macbook-neo-13-inch-8gb-256gb', 'FPT-00926644', '8GB', '256GB SSD', 'Xanh Indigo', 19490000, 18790000, 8),
    -- https://fptshop.com.vn/may-tinh-xach-tay/macbook-neo-13-inch-8gb-256gb?sku=00926641
    ('macbook-neo-13-inch-8gb-256gb', 'FPT-00926641', '8GB', '256GB SSD', 'Bạc', 19490000, 18990000, 8),
    -- https://fptshop.com.vn/may-tinh-xach-tay/macbook-neo-13-inch-8gb-512gb?sku=00926638
    ('macbook-neo-13-inch-8gb-256gb', 'FPT-00926638', '8GB', '512GB SSD', 'Hồng Phớt', 21990000, 21490000, 6),
    -- https://fptshop.com.vn/may-tinh-xach-tay/macbook-neo-13-inch-8gb-512gb?sku=00926639
    ('macbook-neo-13-inch-8gb-256gb', 'FPT-00926639', '8GB', '512GB SSD', 'Vàng Citrus', 21990000, 21290000, 7),
    -- https://fptshop.com.vn/may-tinh-xach-tay/macbook-neo-13-inch-8gb-512gb?sku=00926640
    ('macbook-neo-13-inch-8gb-256gb', 'FPT-00926640', '8GB', '512GB SSD', 'Xanh Indigo', 21990000, 21290000, 7),
    -- https://fptshop.com.vn/may-tinh-xach-tay/macbook-neo-13-inch-8gb-512gb?sku=00926637
    ('macbook-neo-13-inch-8gb-256gb', 'FPT-00926637', '8GB', '512GB SSD', 'Bạc', 21990000, 21490000, 6),
    -- https://fptshop.com.vn/may-tinh-xach-tay/macbook-pro-14-m5-2026-10cpu-10gpu-16gb-1tb-96w?sku=00927287
    ('macbook-pro-14-m5-2026-10cpu-10gpu-16gb-1tb-96w', 'FPT-00927287', '16GB', '1TB SSD', 'Bạc', 55490000, 52990000, 4),
    -- https://fptshop.com.vn/may-tinh-xach-tay/macbook-pro-14-m5-2026-10cpu-10gpu-16gb-1tb-96w?sku=00927288
    ('macbook-pro-14-m5-2026-10cpu-10gpu-16gb-1tb-96w', 'FPT-00927288', '16GB', '1TB SSD', 'Đen Không Gian', 55490000, 52990000, 5),
    -- https://fptshop.com.vn/may-tinh-xach-tay/msi-modern-14-f1mg-432vn-core-5-120u?sku=00928695
    ('msi-modern-14-f1mg-432vn-core-5-120u', 'FPT-00928695', '16GB', '512GB SSD', 'Bạc', 22490000, 20890000, 11);

LOCK TABLE brands, categories, products, product_specifications, product_images IN SHARE ROW EXCLUSIVE MODE;

INSERT INTO brands (name, description, logo_url, active)
SELECT 'MSI', 'Thương hiệu máy tính và linh kiện đến từ Đài Loan.', 'https://cdn.simpleicons.org/msi', TRUE
WHERE NOT EXISTS (SELECT 1 FROM brands WHERE lower(name) = 'msi');

UPDATE brands
SET logo_url = 'https://cdn.simpleicons.org/' || lower(btrim(name))
WHERE (logo_url IS NULL OR btrim(logo_url) = '')
  AND lower(btrim(name)) IN ('apple', 'asus', 'dell', 'hp', 'lenovo', 'acer', 'msi');

CREATE TEMP TABLE verified_laptop_parents ON COMMIT DROP AS
SELECT s.media_key, b.id AS brand_id, c.id AS category_id
FROM verified_laptop_seed s
JOIN LATERAL (
    SELECT id FROM brands WHERE active AND lower(name) = lower(s.brand) ORDER BY id LIMIT 1
) b ON TRUE
JOIN LATERAL (
    SELECT id FROM categories WHERE active AND lower(name) = lower(s.category) ORDER BY id LIMIT 1
) c ON TRUE;

DO $$
BEGIN
    IF (SELECT count(*) FROM verified_laptop_parents) <> (SELECT count(*) FROM verified_laptop_seed) THEN
        RAISE EXCEPTION 'Thiếu thương hiệu hoặc danh mục đang hoạt động cho lô laptop';
    END IF;
END $$;

INSERT INTO products (brand_id, category_id, name, description, status, active)
SELECT parents.brand_id, parents.category_id, s.name, s.description, 'ACTIVE', TRUE
FROM verified_laptop_seed s
JOIN verified_laptop_parents parents USING (media_key)
WHERE NOT EXISTS (
    SELECT 1 FROM products p WHERE p.brand_id = parents.brand_id AND lower(p.name) = lower(s.name)
)
ORDER BY s.media_key;

CREATE TEMP TABLE verified_laptop_ids ON COMMIT DROP AS
SELECT s.media_key, product.id
FROM verified_laptop_seed s
JOIN verified_laptop_parents parents USING (media_key)
JOIN LATERAL (
    SELECT id FROM products WHERE brand_id = parents.brand_id AND lower(name) = lower(s.name) ORDER BY id LIMIT 1
) product ON TRUE;

INSERT INTO product_specifications (product_id, cpu, gpu, screen_size, screen_resolution, refresh_rate, battery, weight, os)
SELECT p.id, s.cpu, s.gpu, s.screen_size, s.screen_resolution, s.refresh_rate, s.battery, s.weight, s.os
FROM verified_laptop_seed s
JOIN verified_laptop_ids p USING (media_key)
WHERE NOT EXISTS (SELECT 1 FROM product_specifications spec WHERE spec.product_id = p.id);

UPDATE product_specifications spec
SET refresh_rate = s.refresh_rate
FROM verified_laptop_seed s
JOIN verified_laptop_ids p USING (media_key)
WHERE spec.product_id = p.id AND NULLIF(btrim(spec.refresh_rate), '') IS NULL;

WITH gallery AS (
    SELECT p.id AS product_id, view_no,
           'https://laptopstore-media.ladux-media.workers.dev/uploads/products/' || s.media_key || '/' ||
           CASE WHEN view_no = 1 THEN 'cover.webp' ELSE 'view-' || lpad(view_no::text, 2, '0') || '.webp' END AS image_url
    FROM verified_laptop_seed s
    JOIN verified_laptop_ids p USING (media_key)
    CROSS JOIN LATERAL generate_series(1, s.image_count) AS view_no
)
INSERT INTO product_images (product_id, image_url, is_primary)
SELECT g.product_id, g.image_url,
       g.view_no = 1 AND NOT EXISTS (
           SELECT 1 FROM product_images i WHERE i.product_id = g.product_id AND i.is_primary
       )
FROM gallery g
WHERE NOT EXISTS (
    SELECT 1 FROM product_images i WHERE i.product_id = g.product_id AND i.image_url = g.image_url
)
ORDER BY g.product_id, g.view_no;

DO $$
BEGIN
    -- Khóa SKU theo thứ tự ID trước khi sửa giá hoặc kiểm tra lịch sử kho.
    PERFORM pv.id
    FROM product_variants pv
    JOIN verified_laptop_variant_seed v ON v.sku = pv.sku
    ORDER BY pv.id
    FOR UPDATE OF pv;

    IF EXISTS (
        SELECT 1 FROM pg_attribute
        WHERE attrelid = 'product_variants'::regclass AND attname = 'discount_price' AND NOT attisdropped
    ) THEN
        INSERT INTO product_variants (product_id, sku, ram, storage, color, price, discount_price, status, active)
        SELECT p.id, v.sku, v.ram, v.storage, v.color, v.list_price,
               NULLIF(v.selling_price, v.list_price), 'ACTIVE', TRUE
        FROM verified_laptop_variant_seed v
        JOIN verified_laptop_ids p USING (media_key)
        ON CONFLICT (sku) DO NOTHING;

        -- Bổ sung giá niêm yết cho các SKU từng nhập khi chỉ có cột giá bán.
        UPDATE product_variants pv
        SET price = v.list_price, discount_price = v.selling_price, updated_at = CURRENT_TIMESTAMP
        FROM verified_laptop_variant_seed v
        JOIN verified_laptop_ids p USING (media_key)
        WHERE pv.product_id = p.id AND pv.sku = v.sku AND pv.discount_price IS NULL
          AND pv.price = v.selling_price AND v.list_price > v.selling_price;
    ELSE
        INSERT INTO product_variants (product_id, sku, ram, storage, color, price, status, active)
        SELECT p.id, v.sku, v.ram, v.storage, v.color, v.selling_price, 'ACTIVE', TRUE
        FROM verified_laptop_variant_seed v
        JOIN verified_laptop_ids p USING (media_key)
        ON CONFLICT (sku) DO NOTHING;
    END IF;

    IF EXISTS (
        SELECT 1 FROM verified_laptop_variant_seed v
        JOIN verified_laptop_ids p USING (media_key)
        JOIN product_variants current_variant ON current_variant.sku = v.sku
        WHERE current_variant.product_id <> p.id
    ) THEN
        RAISE EXCEPTION 'SKU của lô laptop đã thuộc về sản phẩm khác';
    END IF;

    WITH opened AS (
        UPDATE product_variants pv
        SET quantity = v.initial_quantity, updated_at = CURRENT_TIMESTAMP
        FROM verified_laptop_variant_seed v
        WHERE pv.sku = v.sku AND pv.active AND pv.status = 'ACTIVE' AND pv.quantity = 0
          AND NOT EXISTS (SELECT 1 FROM stock_movements m WHERE m.variant_id = pv.id)
        RETURNING pv.id, pv.sku, pv.quantity
    )
    INSERT INTO stock_movements (variant_id, type, delta, quantity_before, quantity_after,
                                 reference_type, reference_id, operation_key, note)
    SELECT id, 'IN', quantity, 0, quantity,
           'DEMO_SEED', sku, 'verified-laptop-opening-' || sku, 'Tồn kho khởi tạo cho dữ liệu mẫu'
    FROM opened;
END $$;
