# 18 — Nghiệp vụ: Mua hàng / nhập kho (module `procurement/`)

> Nguồn: `backend/src/main/java/org/akira/laptopstore/procurement/` (controller/entity/service/impl).

## 1. Trách nhiệm module

Module `procurement/` quản lý **nhà cung cấp (supplier)** và **phiếu nhập hàng (purchase order)**: tạo phiếu nháp, nhận hàng (ghi tăng tồn qua `inventory/`), và đóng phiếu. Procurement **không tự đổi tồn kho** — khi nhận hàng, nó gọi contract `inventory/`, vốn mới là owner duy nhất của `product_variants.quantity`.

## 2. Entity & bảng

| Entity | Bảng | Cột then chốt |
|--------|------|---------------|
| `Supplier` (`procurement/entity/Supplier.java`) | `suppliers` | trạng thái ACTIVE/INACTIVE, phone/email/address |
| `PurchaseOrder` (`procurement/entity/PurchaseOrder.java`) | `purchase_orders` | `status` (DRAFT/PARTIALLY_RECEIVED/RECEIVED/CLOSED/CANCELLED), `received_at` |
| `PurchaseOrderItem` (`procurement/entity/PurchaseOrderItem.java`) | `purchase_order_items` | `quantity`, `received_quantity`, `unit_cost` |

## 3. API chính

### `PurchaseOrderController` — prefix `/api/v1/staff/purchase-orders`
`GET /`, `GET /{id}`, `POST /` (tạo), `POST /{id}/receive` (nhận hàng), `POST /{id}/cancel`, `POST /{id}/close`.

Phân quyền (`SecurityConfig`): xem/tạo/nhận hàng cho STAFF/ADMIN; **hủy và đóng phiếu chỉ ADMIN** (`POST /staff/purchase-orders/*/cancel` và `/*/close` → `hasRole("ADMIN")`).

### `SupplierController`
`GET /staff/suppliers`, `GET /staff/suppliers/{id}` (STAFF/ADMIN); `POST|PUT /admin/suppliers`, `PATCH /admin/suppliers/{id}/status` (ADMIN).

## 4. Luồng nghiệp vụ

### Tạo phiếu (`createPurchaseOrder`)
Tạo phiếu `status = "DRAFT"`, mỗi item `received_quantity = 0`.

### Nhận hàng (`receivePurchaseOrder`, `PurchaseOrderServiceImpl`)
1. Khóa phiếu; chặn nếu `status ∈ {RECEIVED, CANCELLED, CLOSED}` → `400 INVALID_PO_STATE`.
2. Gọi `inventoryService.receivePurchase(...)` **trước** để tăng tồn + ghi `stock_movements` (bỏ qua các dòng replay idempotent, chỉ trả về dòng thực sự áp dụng).
3. Cộng dồn `received_quantity` cho các dòng được áp dụng; nếu `applied > remaining` → `400 OVER_RECEIVE`.
4. Nếu mọi dòng nhận đủ → `status = "RECEIVED"` (+ `received_at`); chưa đủ → `"PARTIALLY_RECEIVED"`.
5. Một dòng lỗi → rollback cả phiếu (một transaction).

### Hủy / đóng
- `cancelPurchaseOrder`: chỉ khi `DRAFT` (ngược lại `400 INVALID_PO_STATE`) → `CANCELLED`.
- `closePurchaseOrder`: chỉ khi `PARTIALLY_RECEIVED` (ngược lại `400 INVALID_PO_STATE`) → `CLOSED`.

## 5. Bất biến & ràng buộc

- Chuyển trạng thái phiếu: `DRAFT → CANCELLED`; `PARTIALLY_RECEIVED → CLOSED`; phiếu đã `RECEIVED`/`CANCELLED`/`CLOSED` **từ chối nhận thêm** (`INVALID_PO_STATE`).
- Không nhận vượt số đặt: `received_quantity + applied <= quantity`, vi phạm → `OVER_RECEIVE`.
- Nhận hàng idempotent qua `idempotencyKey` truyền xuống `inventory/` (replay không ghi kép, dòng replay bị bỏ qua).
- Toàn bộ nhận hàng là một transaction: lỗi một dòng rollback cả phiếu.

## 6. Tích hợp cross-module

- **procurement → inventory**: `InventoryService.receivePurchase(purchaseOrderId, actorId, idempotencyKey, List<PurchaseStockReceipt>)` — tăng tồn + ghi movement.
- **procurement → catalog**: đọc thông tin biến thể/tồn qua `CatalogVariantQueryService` (`getVariantStock`...) khi dựng phiếu.
- Procurement không chạm repository/entity module khác (Golden Rule #2).
