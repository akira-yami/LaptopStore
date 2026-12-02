# 12 — Nghiệp vụ: Danh mục sản phẩm (module `catalog/`)

> Nguồn: `backend/src/main/java/org/akira/laptopstore/catalog/` (module lớn nhất), `backend/src/main/resources/db/migration/V2,V21,V23,V25,V27`.

## 1. Trách nhiệm module

Module `catalog/` sở hữu **cây danh mục bán hàng**: thương hiệu, danh mục, sản phẩm, biến thể (variant), ảnh/media và thông số kỹ thuật. Nó cung cấp API đọc công khai (`/products`, `/discovery`) và API quản trị (`/admin/...`). Catalog là **nguồn chân lý về giá và metadata sản phẩm**, nhưng theo Golden Rule #4 **catalog không phải owner của tồn kho**: `product_variants.quantity` chỉ được thay đổi trong một transaction do `inventory/` mở (xem mục 5).

## 2. Entity & bảng

| Entity | Bảng | Cột then chốt |
|--------|------|---------------|
| `Brand` (`catalog/entity/Brand.java`) | `brands` | `active` (soft-delete qua `@SQLDelete`/`@SQLRestriction`) |
| `Category` (`catalog/entity/Category.java`) | `categories` | `active` |
| `Product` (`catalog/entity/Product.java`) | `products` | `status`, `active`, `brand_id`, `category_id` |
| `ProductVariant` (`catalog/entity/ProductVariant.java`) | `product_variants` | `sku` UNIQUE, `quantity`, `status`, `price`, `discount_price` (V21), soft-delete `active` |
| `ProductImage` (`catalog/entity/ProductImage.java`) | `product_images` | — |
| `ProductMedia` (`catalog/entity/ProductMedia.java`) | `product_media` (V25), theo dõi R2 (V27) | — |
| `ProductSpecification` (`catalog/entity/ProductSpecification.java`) | `product_specifications` | — |

`ProductVariant` có các trường dẫn xuất `@Transient`: `hasValidDiscount()`, `getEffectivePrice()` (trả `discountPrice` nếu hợp lệ, ngược lại `price`), `getDiscountPercent()`.

## 3. API chính

| Controller | Prefix | Ghi chú |
|------------|--------|---------|
| `ProductController` | `/api/v1/products` | `GET /`, `GET /{id}`, `GET /search`, `GET /{id}/images`, `GET /{id}/specification` |
| `AdminProductController` | `/api/v1/admin/products` | CRUD sản phẩm/variant (ADMIN) |
| `BrandController` / `AdminBrandController` | `/api/v1/brands` / `/admin/...` | đọc công khai / quản trị |
| `CategoryController` / `AdminCategoryController` | `/api/v1/categories` / `/admin/...` | đọc công khai / quản trị |
| `DiscoveryController` | `/api/v1/discovery` | `GET /suggestions` (gợi ý tìm kiếm) |
| `ProductMediaController`, `LegacyProductMediaController` | media / `/uploads/**` | phục vụ ảnh; Legacy phục vụ ảnh cũ (GET/HEAD) |

Danh sách trả `common.dto.PageResponse<T>` (page từ 0, size 20, max 100).

## 4. Luồng nghiệp vụ

- **Soft delete**: xóa Brand/Category/Product/Variant không xóa hàng DB mà đặt `active = false` (`@SQLDelete`), và mọi truy vấn thường bị lọc `active = true` (`@SQLRestriction`).
- **Đọc cho checkout** (`CatalogCheckoutServiceImpl`): `lockAndGetSellableVariants` khóa dòng (`findAllByIdInForUpdate`), **sắp xếp ID tăng dần** (`validateAndOrderIds` → `distinct().sorted()`) để tránh deadlock, kiểm tra variant + product đều `ACTIVE`, trả `CheckoutVariantSnapshot` dùng `getEffectivePrice()`.
- **Indexing embedding** (V23): trigger PostgreSQL `ai_capture_product_change` tự enqueue `ai_catalog_embedding_jobs` khi `products`/`product_variants`/`product_specifications`/`brands`/`categories` đổi dữ liệu liên quan — **không phải Java ghi trực tiếp**, mà do DB trigger. `ai/` tiêu thụ hàng đợi này (xem `20-nghiep-vu-ai.md`).

## 5. Bất biến & ràng buộc

- **Catalog KHÔNG tự đổi tồn kho một cách độc lập**: `deductStock` và `adjustStock` trong `CatalogCheckoutServiceImpl` đều `@Transactional(propagation = Propagation.MANDATORY)` — bắt buộc chạy **bên trong transaction đã mở sẵn** (từ `inventory/`, nơi ghi `stock_movements`). Không có transaction cha → ném lỗi. Đây là cách thực thi Golden Rule #4.
- Khóa dòng bằng `findByIdForUpdate` khi trừ/điều chỉnh tồn, chặn số âm (`OUT_OF_STOCK`).
- `sku` UNIQUE; `discount_price` chỉ áp dụng khi `> 0` và `< price` (`hasValidDiscount`).
- Vô hiệu hóa Brand/Category còn sản phẩm active → `409`: `BRAND_HAS_ACTIVE_PRODUCTS` (`BrandServiceImpl.ensureNoActiveProducts`), `CATEGORY_HAS_ACTIVE_PRODUCTS` (`CategoryServiceImpl.ensureNoActiveProducts`).

## 6. Tích hợp cross-module

- **catalog cung cấp contract** (chỉ service nội bộ, không controller):
  - `CatalogCartQueryService` (`getVariant`, `getVariants(Collection<Long>)` → `CartVariantSnapshot`) cho `cart/`.
  - `CatalogCheckoutService` (`lockAndGetSellableVariants`, `deductStock`, `adjustStock`) cho `order/`, `inventory/`.
  - `CatalogVariantQueryService` (`getVariantStock`, `getVariantStocks`, `getLowStockVariants`) cho `inventory/`, `procurement/`.
  - `CatalogAiQueryService` cho `ai/`.
- Các module khác chỉ nhận DTO record bất biến (`CartVariantSnapshot`, `CheckoutVariantSnapshot`, `VariantStockSnapshot`), không chạm repository/entity catalog (Golden Rule #2).
