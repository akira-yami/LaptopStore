# Module payment — Thanh toán

**Owner đề xuất:** D theo [bảng ownership](../../../../../../../docs/architecture/03-ownership.md). Chưa gán thành viên thật. **Trạng thái:** skeleton hướng dẫn; các class dưới đây chưa triển khai. Thiết kế chi tiết cần được nhóm chốt khi nhận task.

## Trách nhiệm

Bản ghi thanh toán COD, thanh toán online mô phỏng và tích hợp VNPay ở giai đoạn sau. Xác minh callback và ghi giao dịch.

## Cần viết gì

| Thành phần | Class định hướng |
|---|---|
| Entity | Payment, PaymentTransaction |
| Repository | PaymentRepository, PaymentTransactionRepository |
| Service | PaymentService |
| Controller | PaymentController, PaymentCallbackController |
| Request | StartPaymentRequest, RecordCodPaymentRequest |
| Response/contract | PaymentResponse, PaymentSessionResponse |

Đây là danh sách gợi ý theo use case, không bắt buộc tạo đủ class trước khi có nhu cầu.

## Dữ liệu và phụ thuộc

**Dữ liệu sở hữu:** payments, payment_transactions, refund_requests, refund_request_evidence, store_credit_wallets, store_credit_entries.

**Được gọi:** order.service qua OrderQueryService/OrderPaymentService. Không đọc OrderRepository hoặc ghi entity Order trực tiếp. Không gọi repository/entity module khác. Xem [allowlist và contract](../../../../../../../docs/architecture/04-dependencies.md).

## Bất biến và ràng buộc

- Order được tạo trước; payment khởi tạo bằng request riêng sau checkout. Tạo order không đồng nghĩa đã có giao dịch payment.
- Số tiền lấy từ snapshot order, không tin amount/status do browser gửi.
- Callback phải kiểm tra nguồn/chữ ký theo provider, mã tham chiếu, tiền, currency và kết quả. Redirect browser chỉ dùng hiển thị.
- Deduplicate bằng provider transaction id/event id và khóa payment; nhận callback lặp không tạo giao dịch hay cập nhật order lần hai.
- Ghi payment/transaction và phối hợp trạng thái order qua service trong cùng transaction DB. `orders` không có cột payment projection. Gọi HTTP provider ở ngoài transaction giữ khóa.
- Thanh toán thành công đến sau hủy: lưu chứng cứ và trạng thái cần đối soát trong `payments.status`/`payment_transactions.status`, không đổi order CANCELLED, không rollback mất giao dịch. ERD không có cột `reconciliation_status`; hoàn tiền tự động ngoài MVP.
- Endpoint mô phỏng chỉ mở profile dev/test, có xác thực phù hợp; không dùng nó làm webhook production. Thu COD qua `PUT /api/v1/payments/cod` chỉ STAFF/ADMIN xác nhận sau giao hàng và ghi nhận `collectedByUserId`, `collectedAt` (migration V20, trả về trong `PaymentResponse`).
- `PaymentStatus` bổ sung `REFUNDED` (chặn khởi tạo VNPay payment session mới và không bị callback FAILED đến trễ ghi đè).

## Luồng triển khai điển hình

Kiểm tra order/ownership → lập payment → tạo session ngoài khóa DB → nhận callback → khóa payment/order → ghi payment transaction, cập nhật `payments.status` và phối hợp trạng thái order.

## Yêu cầu hoàn / hủy hợp nhất (`refund-request`)

- Áp dụng thống nhất cho mọi phương thức (`COD`, `VNPAY`, `STORE_CREDIT`) khi đơn ở `{CONFIRMED, PACKING, DELIVERY_FAILED, DELIVERED}` (`reason` bắt buộc 1–1.000 ký tự, tối đa 3 ảnh minh chứng tùy chọn). Số tiền lấy từ payment `PAID` hoặc `totalAmount` của đơn COD chưa thu tiền (Flyway V12 & V19).
- Bị chặn tại `CREATED`, `PENDING_PAYMENT`, `WAITING_CONFIRMATION`, `SHIPPING`, `CANCELLED`, `RETURNED` (`409 REFUND_NOT_ALLOWED_FOR_STATUS`). Khi gửi yêu cầu, `OrderRefundService.prepareRefund` bật `orders.refund_hold = true`.
- `PUT /api/v1/admin/refund-requests/{id}/decision`: `ADMIN` duyệt (`{"approved":true}`, đã bỏ `returnOrder` khỏi `ReviewRefundRequest`) hoặc từ chối (`{"approved":false,"note":"..."}`). Nếu đơn đang `SHIPPING`, chặn duyệt với `409 REFUND_ORDER_STATUS_CHANGED`.
- Khi duyệt, `OrderRefundService.confirmRefund` tự quyết định `CANCELLED` (`CONFIRMED`/`PACKING`/`DELIVERY_FAILED`) hoặc `RETURNED` (`DELIVERED`), hoàn kho, nhả coupon và đảo điểm loyalty nếu trả hàng. Nếu payment đã `PAID` (`VNPAY`/`STORE_CREDIT`), hệ thống cộng StoreCredit (`creditedToStoreCredit = true`) và chuyển `PaymentStatus.REFUNDED` trong cùng transaction; nếu COD `PENDING`, payment chuyển `CANCELLED` và không cộng StoreCredit.
- Khi từ chối, hệ thống lưu lý do từ chối và gọi `OrderRefundService.releaseRefundHold(orderId)` để nhả `refund_hold = false`. Khách có thể gửi yêu cầu mới sau khi bị từ chối. Mỗi đơn chỉ có một yêu cầu đang chờ hoặc đã duyệt. Ảnh minh chứng cần quyền chủ đơn hoặc `ADMIN`.

## StoreCredit

- `GET /api/v1/me/store-credit` trả số dư và 20 giao dịch gần đây của chủ ví.
- Chọn `STORE_CREDIT` để thanh toán toàn bộ đơn mới. Listener của `OrderCreatedEvent` trừ số dư và tạo payment `PAID` trong transaction checkout.
- Flyway V13 tạo ví và sổ giao dịch. Mỗi yêu cầu hoàn tiền có tối đa một giao dịch cộng tiền, mỗi đơn có tối đa một giao dịch trừ tiền. Cập nhật số dư và ghi giao dịch thực hiện cùng nhau.

## Bàn giao và kiểm tra

Các ca cần chứng minh: sai chữ ký/số tiền; callback lặp; callback trễ sau hủy; timeout provider; retry session; user tự đánh dấu PAID; COD bị ghi hai lần. Cập nhật API, migration và test module cùng PR; ghi kết quả thật. Owner phối hợp người dùng contract khi đổi input/output/lỗi.

## Quy tắc các tầng và liên kết kiến trúc

Quy tắc và ràng buộc chi tiết cho từng tầng (`controller`, `service`, `repository`, `entity`, `dto`, `mapper`, `integration`) tuân thủ theo [luật tầng](../../../../../../../docs/architecture/02-structure-and-layers.md) và [luồng nghiệp vụ](../../../../../../../docs/architecture/06-business-flows.md).
