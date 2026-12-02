# Module catalog — Danh mục và sản phẩm

**Owner đề xuất:** B theo [bảng ownership](../../../../../../../docs/architecture/03-ownership.md). **Trạng thái:** skeleton hướng dẫn; các class dưới đây chưa triển khai.

## Trách nhiệm

Sở hữu thông tin laptop, biến thể/SKU, giá bán, ảnh, thông số, brand/category. Cột tồn nằm tại `product_variants.quantity` theo ERD, nhưng catalog **không tự cập nhật quantity**; việc đổi tồn phải đi qua inventory service.

## Cần viết gì

| Thành phần | Class định hướng |
|---|---|
| Entity | Product, ProductVariant, ProductImage, ProductSpecification, Category, Brand |
| Repository | ProductRepository, ProductVariantRepository, CategoryRepository, BrandRepository |
| Service | ProductService, CategoryService, BrandService, CatalogVariantQueryService |
| Controller | ProductController, CategoryController, BrandController, AdminProductController |
| Request | CreateProductRequest, UpdateProductRequest, CreateVariantRequest |
| Response/contract | ProductResponse, ProductSummaryResponse, VariantSnapshot, CheckoutVariantSnapshot |

## Dữ liệu và phụ thuộc

**Dữ liệu sở hữu:** products, product_variants, product_images, product_specifications, categories, brands.

**Được gọi:** Không gọi module nghiệp vụ khác. Inventory/procurement/cart/order chỉ được dùng query/contract service của catalog; không import repository/entity.

## Bất biến và ràng buộc

- Product là model chung; RAM/SSD/color nằm ở ProductVariant nếu thay đổi theo SKU.
- ProductSpecification dùng typed columns cho CPU/GPU/màn hình/pin/trọng lượng/OS. `product_id` chỉ là FK nên ERD hiện biểu diễn Product 1:N ProductSpecification.
- Chỉ `sku` được đánh UQ trong ProductVariant; ERD không có cột `slug`. Giá nên dùng BigDecimal không âm; ảnh lưu ở `image_url`.
- ProductVariant có cột `quantity`; chỉ inventory service được thay đổi cột này và phải ghi StockMovement cùng transaction.
- API public chỉ trả product ACTIVE và variant đang bán; admin có query riêng.
- `PATCH /api/v1/admin/products/{id}/status` chỉ chấp nhận `{ACTIVE, INACTIVE}` (không phân biệt hoa thường, lưu dạng chữ hoa; sai trả `400 INVALID_PRODUCT_STATUS`).
- `UpdateProductRequest` đã bỏ `price` và `isActive`; `id` là tùy chọn và nếu truyền phải khớp `{id}` trên path (`400 VALIDATION_ERROR`).
- **Bảo vệ tắt/xóa Brand & Category:** Kết quả kiểm thử trên PostgreSQL thật (`CatalogBrandCategoryDeactivationIntegrationTest`) chứng minh việc vô hiệu hóa `Brand` khi còn `Product` đang hoạt động khiến `GET /api/v1/products` và `GET /api/v1/products/search` lỗi HTTP 500 (`org.hibernate.ObjectNotFoundException` do `@SQLRestriction("active = true")` trên `Brand`/`Category`) và `GET /api/v1/products/{id}` trả `404 PRODUCT_NOT_FOUND`. Do đó `BrandServiceImpl` và `CategoryServiceImpl` chặn `deleteBrand`, `updateBrandStatus(false)`, `deleteCategory`, `updateCategoryStatus(false)` khi còn sản phẩm active (`409 BRAND_HAS_ACTIVE_PRODUCTS` / `409 CATEGORY_HAS_ACTIVE_PRODUCTS`).
- STAFF và ADMIN được đọc catalog nội bộ. ADMIN có quyền tạo, sửa, đổi trạng thái, ẩn danh mục/thương hiệu và tải media. Xem [phân quyền hiện tại](../../../../../../../docs/architecture/13-roles-and-functions.md).
- Checkout dùng `lockAndGetCheckoutVariants(ids)` để chốt giá/trạng thái/SKU snapshot trong transaction; khóa variant theo ID tăng dần.
- Khi cập nhật metadata/giá, tránh ghi đè `quantity` đã được inventory thay đổi đồng thời. Không hard-delete variant đã được tham chiếu.

## Bàn giao và kiểm tra

- API upload ảnh catalog trả URL xem trước như trước. Khi bật `MEDIA_R2_ENABLED`, lưu hình ảnh sản phẩm hoặc logo thương hiệu đẩy ảnh mới sang R2 theo ID, cập nhật đường dẫn catalog và giải phóng dữ liệu ảnh trong PostgreSQL. URL xem trước chuyển hướng đến CDN sau khi lưu. Ảnh cũ trong database vẫn tải qua API. Xem cấu hình tại [DEPLOY_RAILWAY.md](../../../../../../../../DEPLOY_RAILWAY.md).

Các ca cần chứng minh: SKU trùng; ẩn sản phẩm inactive; lọc/phân trang; concurrent update giá; ProductSpecification filter đúng; public không thấy giá nhập. Cập nhật API, migration và test module cùng PR.

Chi tiết entity xem [Entity model](../../../../../../../docs/architecture/11-entity-model.md); phụ thuộc xem [allowlist](../../../../../../../docs/architecture/04-dependencies.md).
