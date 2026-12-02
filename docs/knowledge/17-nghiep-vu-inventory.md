# 17 — Nghiệp vụ: Tồn kho (module `inventory/`)

> Nguồn: `backend/src/main/java/org/akira/laptopstore/inventory/` (controller/entity/service/impl), `backend/AGENTS.md` (Golden Rule #4).

## 1. Trách nhiệm module

Module `inventory/` là **chủ use-case DUY NHẤT được phép thay đổi tồn kho** (`product_variants.quantity`). Mọi thay đổi tồn — trừ khi bán, hoàn khi hủy/trả, nhập hàng, điều chỉnh thủ công — đều đi qua `inventory/`, và mỗi lần đều ghi một dòng `stock_movements` trong **cùng transaction**. Đây là cách thực thi Golden Rule #4.

## 2. Entity & bảng

| Entity | Bảng | Cột then chốt |
|--------|------|---------------|
| `StockMovement` (`inventory/entity/StockMovement.java`) | `stock_movements` | `operation_key` UNIQUE (chống trùng xử lý — idempotent toàn cục); `delta` (âm/dương); `quantity_before`/`quantity_after`; `variant_id`; `type` (IMPORT/EXPORT/ADJUSTMENT); `reference_type`/`reference_id` (PURCHASE_ORDER/SALES_ORDER...); `note`; `created_by_user_id` (chỉ giữ ID, không FK cứng sang `User`) |

## 3. API chính

Controller `inventory/controller/InventoryController.java`, prefix `/api/v1`:

| Method + path | Phân quyền | Mô tả |
|---------------|------------|-------|
| `GET /staff/inventory/movements` | STAFF/ADMIN | Lịch sử biến động kho toàn hệ thống |
| `GET /staff/inventory/variants/{variantId}/history` | STAFF/ADMIN | Lịch sử một biến thể |
| `GET /staff/inventory/low-stock` | STAFF/ADMIN | Biến thể sắp hết hàng |
| `POST /admin/inventory/variants/{variantId}/adjust` | ADMIN | Điều chỉnh thủ công (body có `delta`, `reason`, `idempotencyKey`) |

`adjustStock` tạo `operation_key = "adj-" + variantId + "-" + idempotencyKey` (`InventoryServiceImpl`, dòng ~317).

## 4. Luồng nghiệp vụ

Contract `InventoryService`:
- `deductForOrder(orderId, actorId, lines)` — trừ kho khi tạo đơn.
- `restoreForOrder(...)` — hoàn kho khi hủy đơn.
- `restoreForReturnedOrder(...)` — hoàn kho khi đơn đã giao bị trả (ghi `type` RETURN, tách khỏi CANCEL_RESTORE).
- `adjustStock(variantId, delta, reason, actorId, idempotencyKey)` — điều chỉnh thủ công.
- `receivePurchase(purchaseOrderId, actorId, idempotencyKey, List<PurchaseStockReceipt>)` — nhận hàng từ `procurement/`.

Mỗi thao tác: gọi `catalogCheckoutService.deductStock`/`adjustStock` để đổi `product_variants.quantity` (trong transaction đang mở), rồi `recordMovement(StockMovement)` ghi `stock_movements` cùng transaction.

## 5. Bất biến & ràng buộc

- **Inventory là owner DUY NHẤT đổi `product_variants.quantity`** (Golden Rule #4). Catalog chỉ cung cấp `deductStock`/`adjustStock` dạng `Propagation.MANDATORY` để inventory gọi; không ai khác gọi.
- Luôn ghi `stock_movements` **cùng transaction** với mỗi thay đổi quantity.
- `operation_key` UNIQUE toàn cục → mọi thao tác idempotent, replay cùng key không ghi kép.
- Khóa biến thể theo **ID tăng dần** (qua `CatalogCheckoutServiceImpl.validateAndOrderIds`) khi xử lý nhiều biến thể → tránh deadlock.
- `quantity` **không được âm**: catalog `adjustStock` chặn với `400 OUT_OF_STOCK`; `deductStock` ném `ValidationException` ("Not enough stock for product variant") khi tồn < số cần trừ. (Lưu ý: mã `INSUFFICIENT_STOCK` **không tồn tại** trong code hiện tại.)

## 6. Tích hợp cross-module

- **inventory → catalog**: `CatalogCheckoutService.deductStock` / `adjustStock` (thay đổi quantity trong transaction inventory mở).
- **inventory → user**: `UserService.getPublicProfiles` (hiển thị tên người thực hiện thao tác trong lịch sử movement).
- **order → inventory**: `deductForOrder` / `restoreForOrder` / `restoreForReturnedOrder`.
- **procurement → inventory**: `receivePurchase(List<PurchaseStockReceipt>)`.
