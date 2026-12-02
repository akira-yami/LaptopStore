# 13 — Nghiệp vụ: Giỏ hàng (module `cart/`)

> Nguồn: `backend/src/main/java/org/akira/laptopstore/cart/`, `backend/src/test/java/org/akira/laptopstore/cart/CartArchitectureTest.java`.

## 1. Trách nhiệm module

Module `cart/` quản lý **giỏ hàng cá nhân của mỗi người dùng** (một giỏ/user) và cung cấp contract khóa giỏ cho `order/` tại thời điểm checkout. Cart không giữ giá/tồn kho của riêng mình — nó đọc qua contract `CatalogCartQueryService` của `catalog/` (ArchUnit chặn truy cập trực tiếp).

## 2. Entity & bảng

| Entity | Bảng | Ràng buộc |
|--------|------|-----------|
| `Cart` (`cart/entity/Cart.java`) | `carts` | `user_id` UNIQUE (`uk_carts_user_id`) → **một giỏ / một user** |
| `CartItem` (`cart/entity/CartItem.java`) | `cart_items` | thuộc một `Cart` |

## 3. API chính

Controller `cart/controller/CartController.java`, prefix `/api/v1/me/cart`. Người thao tác lấy từ principal `@AuthenticationPrincipal CustomUserDetails` → `getId()`:

| Method + path | Mô tả |
|---------------|-------|
| `GET /api/v1/me/cart` | Lấy giỏ hiện tại (`CartResponse`) |
| `POST /api/v1/me/cart/items` | Thêm item |
| `PATCH /api/v1/me/cart/items/{cartItemId}` | Cập nhật số lượng |
| `DELETE /api/v1/me/cart/items/{cartItemId}` | Xóa một item |
| `DELETE /api/v1/me/cart/items/clear` | Xóa sạch giỏ |

**Phân quyền** đặt ở `SecurityConfig`, không ở controller: `auth.requestMatchers("/api/v1/me/cart/**", "/api/v1/me/orders/**").hasRole("USER")` — chỉ tài khoản `ROLE_USER` mua hàng được. Matcher cụ thể này đứng **trước** `"/api/v1/me/**".authenticated()` (first match wins).

## 4. Luồng nghiệp vụ

- **Thêm/sửa item**: service xác thực variant tồn tại và còn bán qua `CatalogCartQueryService.getVariant`/`getVariants` (trả `CartVariantSnapshot`), rồi lưu `CartItem`.
- **Khóa giỏ cho checkout** (`CartServiceImpl.lockAndGetCheckoutCart(userId[, selectedCartItemIds])`): trả `CartSnapshot` để `order/` tính tiền; có bản chọn item con (`selectedCartItemIds`) hoặc toàn bộ.
- **Dọn giỏ sau khi mua** (`clearPurchasedItems(userId, cartItemIds)`): `order/` gọi sau khi đặt đơn thành công để xóa đúng những item đã mua.

## 5. Bất biến & ràng buộc

- `carts.user_id` UNIQUE: mỗi user tối đa một giỏ.
- **Bảo mật chỉ ở controller qua principal**: mọi thao tác dùng `userDetails.getId()`, không nhận userId từ body/param → không thể thao tác giỏ người khác.
- **ArchUnit riêng** (`CartArchitectureTest.cartMustUseCatalogContractsInsteadOfWebOrPersistenceLayers`): lớp trong `..cart..` **không được** phụ thuộc `..catalog.controller..`, `..catalog.entity..`, `..catalog.repository..` — bắt buộc đi qua service contract + DTO.

## 6. Tích hợp cross-module

- **cart → catalog**: đọc giá/tồn qua `CatalogCartQueryService` (`getVariant`, `getVariants`) → `CartVariantSnapshot`.
- **order → cart**: `order/` gọi `CartService.lockAndGetCheckoutCart` (khóa + lấy snapshot) và `clearPurchasedItems` (dọn sau mua). Cart không gọi ngược order.
- Cart không chạm repository/entity của module khác (Golden Rule #2, có test ArchUnit riêng cho cart).
