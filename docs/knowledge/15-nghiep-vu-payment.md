# 15 — Nghiệp vụ: Thanh toán & hoàn tiền (module `payment/`)

> Nguồn: `backend/src/main/java/org/akira/laptopstore/payment/` (controller/entity/enums/service/integration), migration V5/V7/V12/V13/V19/V20/V22. Cổng VNPay xem `36-vnpay-gateway.md`.

## 1. Trách nhiệm module

Module `payment/` quản lý **thanh toán đơn hàng** (COD, online qua VNPay, và ví StoreCredit), **giao dịch cổng thanh toán**, và **yêu cầu hoàn tiền** (refund request). Nó phối hợp với `order/` để xác minh đơn và xác nhận đã thu tiền, nhưng không tự quyết định trạng thái đơn — nó gọi contract của `order/`.

## 2. Entity & bảng

| Entity | Bảng | Cột then chốt |
|--------|------|---------------|
| `Payment` (`payment/entity/Payment.java`) | `payments` | `order_id` FK + **UNIQUE** (một payment/đơn); `method`/`amount`/`status`; hạn thanh toán |
| `PaymentTransaction` (`payment/entity/PaymentTransaction.java`) | `payment_transactions` | `provider_transaction_id` UNIQUE (V5/V7) |
| `RefundRequest` (`payment/entity/RefundRequest.java`) | `refund_requests` (V12) | yêu cầu hoàn tiền |
| `RefundRequestEvidence` (`payment/entity/RefundRequestEvidence.java`) | `refund_request_evidence` | bằng chứng đính kèm (multipart) |
| StoreCredit (ví) | `store_credit*` (V13/V22) | không có folder entity riêng — gồm `StoreCreditService`, `StoreCreditRepository`, `StoreCreditResponse` |

Enum (`payment/enums/`): `PaymentMethod`, `PaymentProvider`, `PaymentStatus` (`PENDING`/`PAID`/`FAILED`/`CANCELLED`/`REFUNDED`), `PaymentTransactionStatus`, `RefundRequestStatus`.

## 3. API chính

| Controller | Prefix / endpoint | Phân quyền |
|------------|-------------------|------------|
| `PaymentController` | `/api/v1/payments`: `POST` khởi tạo, `GET /{id}`, `GET /order/{orderId}`, `GET /staff/by-orders`, **`PUT /cod`**, `POST /{paymentId}/vnpay-session` | USER (tự xem/khởi tạo), `PUT /cod` + `/staff/by-orders` STAFF/ADMIN |
| `PaymentCallbackController` | `/api/v1/payments/vnpay`: `GET /ipn`, `GET /return` | public (VNPay không gửi JWT) |
| `PaymentTransactionController` | giao dịch cổng | — |
| `RefundRequestController` | `/me/orders/{orderId}/refund-request` (GET/POST multipart), `/me/refund-requests/{id}/evidence/{eid}`, `/admin/refund-requests`, `PUT /admin/refund-requests/{id}/decision` | USER / ADMIN |
| `StoreCreditController` | `/api/v1/me/store-credit` (`GET`) | USER |

## 4. Luồng nghiệp vụ

- **COD** (`PUT /payments/cod`, `recordCodPayment`): STAFF/ADMIN xác nhận đã thu tiền sau khi giao; lưu người thu + thời điểm thu (V20).
- **Online (VNPay)**: khởi tạo attempt `PENDING` kèm idempotency → tạo `PaymentTransaction` + URL (`createVnpaySession`); VNPay gọi lại `GET /ipn` / `GET /return` để **xác minh ngoài transaction mua hàng**; khi `PaymentStatus.REFUNDED` thì chặn khởi tạo lại.
- **Hoàn tiền**: khách gửi `refund-request` (có bằng chứng); ADMIN duyệt tại `PUT /admin/refund-requests/{id}/decision`. Khi duyệt, **tiền hoàn hợp nhất vào ví StoreCredit** (`StoreCreditService.creditRefund`) và `Payment.status` chuyển `REFUNDED`.
- **Thanh toán bằng StoreCredit khi checkout**: `StoreCreditService.payForOrder` trừ ví; số dư không đủ → `409 INSUFFICIENT_STORE_CREDIT`.

## 5. Bất biến & ràng buộc

- `payments.order_id` UNIQUE: mỗi đơn tối đa một Payment.
- `payment_transactions.provider_transaction_id` UNIQUE: chống ghi trùng callback.
- Các thao tác ví StoreCredit (`creditRefund`, `creditCancellation`, `payForOrder`) đều `@Transactional(propagation = Propagation.MANDATORY)` — chỉ chạy trong transaction cha (đảm bảo cộng/trừ ví cùng transaction với thay đổi đơn/payment).
- `creditCancellation` **idempotent theo đơn** (trả `false` nếu đã hoàn trước đó) → chống hoàn kép khi hủy đơn đã thanh toán.
- Thiếu số dư ví → `409 INSUFFICIENT_STORE_CREDIT`.
- Thao tác tự xử lý đơn của chính mình bị chặn (`SELF_*` — xem `14-nghiep-vu-order.md`).

## 6. Tích hợp cross-module

- **payment → order**: gọi `OrderPaymentService.confirmOnlinePayment(orderId)` để CONFIRMED đơn sau khi thanh toán xác minh; gọi `OrderQueryService` (`validateOrderForOnlinePayment`, `validateOrderForCodPayment`, `getOnlinePaymentDeadline`, `getOrderTotalAmount`). `order/` khai báo lệnh xác nhận; `payment/` thực thi phần thanh toán.
- **payment ↔ StoreCredit**: ví là một phần của `payment/`, dùng cho hoàn tiền và thanh toán checkout.
- Cổng VNPay: `payment/integration/VnPayGateway.java` + `payment/config/VnPayProperties.java` + `VnPayCallbackService` (chi tiết `36-vnpay-gateway.md`).
