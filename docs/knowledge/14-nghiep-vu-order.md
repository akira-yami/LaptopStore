# 14 — Nghiệp vụ: Đơn hàng (module `order/`)

> Nguồn: `backend/src/main/java/org/akira/laptopstore/order/` (`entity/`, `entity/enums/`, `statemachine/OrderStateMachine.java`, `service/`, `controller/OrderController.java`), tham chiếu `backend/docs/architecture/06-business-flows.md`.

## 1. Trách nhiệm module

Module `order/` sở hữu **đơn hàng và vòng đời trạng thái đơn**: tạo đơn từ giỏ (checkout), truy vấn đơn của khách và của nhân viên, chuyển trạng thái (state machine), hủy đơn, và điều phối hoàn tiền (refund) cùng `payment/`. Order là **điều phối viên checkout**: khóa giỏ → khóa variant → đánh giá coupon → trừ kho, mọi thứ trong một transaction có thể rollback toàn bộ.

## 2. Entity & bảng

| Entity | Bảng | Cột then chốt |
|--------|------|---------------|
| `Order` (`order/entity/Order.java`) | `orders` | `order_code` UNIQUE; `(user_id, idempotency_key)` UNIQUE (`uq_orders_user_idempotency_key`, V8); `refund_hold` (V19); `note` (V9, giao hàng); snapshot giao hàng `recipient_name`/`recipient_phone`/`shipping_address`; `coupon_code_snapshot`; tiền `subtotal`/`discount_amount`/`shipping_fee`/`total_amount` (BigDecimal) |
| `OrderItem` (`order/entity/OrderItem.java`) | `order_items` | snapshot `product_name`/`variant_name`/`sku`/`unit_price`/`quantity` — **không lưu `line_total`** (tính từ `unit_price * quantity`) |
| `OrderStatusHistory` (`order/entity/OrderStatusHistory.java`) | `order_status_history` | lịch sử chuyển trạng thái |

Enum: `OrderStatus`, `CheckoutPaymentMethod` (`order/entity/enums/`).

## 3. API chính

Controller `order/controller/OrderController.java`, prefix `/api/v1`:

| Method + path | Phân quyền | Mô tả |
|---------------|------------|-------|
| `GET /me/orders` | USER | Danh sách đơn của tôi (lọc `status`) |
| `GET /me/orders/{orderId}` | USER | Chi tiết đơn của tôi |
| `POST /me/orders/preview` | USER | Xem trước (tính tiền, không tạo đơn) |
| `POST /me/orders` | USER | **Tạo đơn** (checkout), trả `201` |
| `POST /me/orders/{orderId}/cancel` | USER | Khách tự hủy |
| `GET /staff/orders`, `/staff/orders/summary`, `/staff/orders/{orderId}` | STAFF/ADMIN | Quản lý đơn |
| `PUT /staff/orders/{orderId}/status` | STAFF/ADMIN | Chuyển trạng thái |

## 4. Luồng nghiệp vụ

### Checkout (`OrderServiceImpl.createOrder`)
1. Giỏ rỗng → `ValidationException`.
2. **Idempotency**: nếu `Idempotency-Key` đã dùng, so khớp dữ liệu đơn cũ; khớp → trả lại đơn cũ; khác → `409 IDEMPOTENCY_CONFLICT`. Trùng đồng thời bị `uq_orders_user_idempotency_key` chặn → cũng `409 IDEMPOTENCY_CONFLICT`.
3. Khóa theo thứ tự **giỏ → variants (ID tăng dần) → coupon** để tránh deadlock.
4. Trừ kho qua `inventory/`, giữ lượt coupon qua `promotion/`, tạo `Order` + `OrderItem` snapshot.
5. Lỗi bất kỳ → **rollback toàn bộ transaction**.

### State machine (`OrderStateMachine.validateTransition`)
Ma trận chuyển hợp lệ:

| Từ | Sang |
|----|------|
| `CREATED` | `PENDING_PAYMENT`, `WAITING_CONFIRMATION` |
| `PENDING_PAYMENT` | `CONFIRMED`, `CANCELLED` |
| `WAITING_CONFIRMATION` | `CONFIRMED`, `CANCELLED` |
| `CONFIRMED` | `PACKING`, `CANCELLED` |
| `PACKING` | `SHIPPING`, `CANCELLED` |
| `SHIPPING` | `DELIVERED`, `DELIVERY_FAILED` |
| `DELIVERY_FAILED` | `SHIPPING`, `CANCELLED` |
| `DELIVERED` | `RETURNED` |
| `CANCELLED`, `RETURNED` | (trạng thái cuối) |

Ràng buộc bổ sung: khách (không phải STAFF) **chỉ được tự chuyển sang `CANCELLED`** và chỉ từ `PENDING_PAYMENT`/`WAITING_CONFIRMATION`; giao lại tối đa 3 lần (`DELIVERY_FAILED → SHIPPING` chặn khi `deliveryAttempts >= 3`).

### Hết hạn thanh toán online
`OrderServiceImpl.expirePendingOrders(Duration)` tự hủy đơn chờ thanh toán online quá hạn (mặc định 15 phút); chu kỳ quét cấu hình `app.order.expire-check-interval-ms` (mặc định 60000 ms).

### Hoàn tiền (`OrderRefundService`)
`prepareRefund(orderId)` → `RefundEligibility`; `confirmRefund(orderId, adminId, refundRequestId)`; `releaseRefundHold(orderId)`. Duyệt hoàn tiền dùng `refund_hold` để chốt trạng thái trung gian.

## 5. Bất biến & ràng buộc

- `order_code` UNIQUE; idempotency UNIQUE theo `(user_id, idempotency_key)`.
- Đơn online phải được CONFIRMED **qua kết quả thanh toán**, không cho staff tự chuyển (`"Đơn online phải được xác nhận qua kết quả thanh toán"`).
- **Chống xung đột lợi ích**: staff/admin không được thao tác đơn của chính mình → `403 SELF_ORDER_OPERATION_FORBIDDEN` (`getOrderOwnerId`/`validateOrderOwner`).
- Đang có yêu cầu hoàn tiền chờ duyệt → chặn chuyển trạng thái với `409 REFUND_REVIEW_PENDING`; xác nhận `RETURNED` cần duyệt refund trước (`409 RETURN_REQUIRES_REFUND_REVIEW`).
- `OrderItem` lưu snapshot giá/tên tại thời điểm mua (không phụ thuộc catalog về sau).

## 6. Tích hợp cross-module

- **order → cart**: `lockAndGetCheckoutCart`, `clearPurchasedItems`.
- **order → catalog**: `CatalogCheckoutService.lockAndGetSellableVariants` (giá/tình trạng bán).
- **order → inventory**: trừ/khôi phục kho (deduct/restore) trong cùng transaction checkout.
- **order → promotion**: giữ/giải phóng lượt coupon + loyalty.
- **order → user**: hồ sơ người nhận / chủ đơn.
- **payment → order**: `payment/` gọi `OrderPaymentService.confirmOnlinePayment(orderId)` và `OrderQueryService` (`validateOrderForOnlinePayment`, `validateOrderForCodPayment`, `getOnlinePaymentDeadline`, `getOrderTotalAmount`) để xác minh và ghi nhận thanh toán.
- **review → order**: `OrderQueryService.getOrderItemForReview`, `validateOrderDelivered`, `getOrderItemIdsByUser/Product`.
