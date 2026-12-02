# Luồng nghiệp vụ và trạng thái

Các luồng là thiết kế đề xuất, cần được nhóm chốt và thống nhất trước khi triển khai. Quyền ở đây bổ sung kiểm tra role, không thay kiểm tra ownership.

## Checkout

1. USER gửi addressId, paymentMethod, couponCode tùy chọn và Idempotency-Key; actorId lấy từ principal. ERD không có cột note trong `orders`.
2. Order kiểm tra key cũ trước; khóa cart và lấy items cần mua; từ chối giỏ trống.
3. User service kiểm tra địa chỉ thuộc khách. Catalog khóa các variant theo ID tăng dần và trả snapshot gồm product/variant name, SKU, giá và trạng thái đang bán.
4. Promotion khóa coupon nếu có, kiểm tra điều kiện bằng snapshot và tính subtotal, discount, shippingFee, total tại server; MVP shippingFee = 0. Tổng không âm; không nhận tổng từ client.
5. Tạo Order PENDING để có orderId trong transaction. Inventory dùng contract catalog để khóa `product_variants` theo ID tăng dần, kiểm tra `quantity` và giảm tồn. Nếu thiếu, trả 409 `INSUFFICIENT_STOCK` và rollback.
6. Inventory append SALE movement gắn orderId; order hoàn tất items/snapshot/history; promotion ghi usage; cart xóa mục đã mua. Mọi việc trong cùng transaction; order tạo sớm cũng rollback nếu bước sau thất bại.
7. Commit rồi trả order. COD chờ xác nhận/giao; online mở payment session bằng request khác. Checkout lỗi ở bất kỳ bước nào rollback toàn bộ.

```mermaid
flowchart TD
    Request[Request checkout] --> Existing{Key đã tồn tại}
    Existing -->|Cùng payload| Previous[Trả đơn cũ]
    Existing -->|Khác payload| Conflict[409 Conflict]
    Existing -->|Chưa có| Cart[Khóa cart]
    Cart --> Catalog[Khóa variant và chốt giá/SKU]
    Catalog --> Coupon[Khóa/kiểm tra coupon nếu có]
    Coupon --> Stock[Khóa product variant và trừ quantity]
    Stock --> Valid{Hợp lệ}
    Valid -->|Không| Rollback[Rollback toàn bộ]
    Valid -->|Có| Save[Ghi order snapshot + ledger + coupon + dọn giỏ]
    Save --> Commit[Commit và trả orderId]
```

## Trạng thái order

| Từ | Đến | Ai và điều kiện | Tác động |
|---|---|---|---|
| PENDING_PAYMENT / WAITING_CONFIRMATION | CANCELLED | Chủ đơn hoặc STAFF/ADMIN khi chưa thanh toán hoặc chưa xác nhận | Hủy trực tiếp, hoàn tồn và lượt coupon một lần |
| CONFIRMED | PACKING | STAFF/ADMIN (chặn nếu `refund_hold = true`) | History |
| CONFIRMED | CANCELLED | STAFF/ADMIN hoặc qua duyệt `refund-request` bởi ADMIN | Hoàn tồn/coupon một lần; nếu `PAID` cộng StoreCredit + `PaymentStatus.REFUNDED` |
| PACKING | SHIPPING | STAFF/ADMIN (chặn nếu `refund_hold = true`) | Ghi thông tin bàn giao |
| PACKING | CANCELLED | STAFF/ADMIN hủy hoặc ADMIN duyệt `refund-request` | Hoàn tồn/coupon một lần; nếu `PAID` cộng StoreCredit + `PaymentStatus.REFUNDED` |
| SHIPPING | DELIVERED | STAFF/ADMIN xác nhận giao | Không đổi stock; COD thu tiền là bước payment riêng |
| SHIPPING | DELIVERY_FAILED | STAFF/ADMIN | Giữ tồn đã trừ |
| DELIVERY_FAILED | SHIPPING | STAFF/ADMIN giao lại (`deliveryAttempts < 3`, chặn nếu `refund_hold = true`) | Không đổi stock |
| DELIVERY_FAILED | CANCELLED | STAFF/ADMIN hủy hoặc ADMIN duyệt yêu cầu đã lưu từ quy trình cũ | Hoàn tồn/coupon đúng một lần; nếu `PAID` cộng StoreCredit + `PaymentStatus.REFUNDED` |
| DELIVERED | RETURNED | ADMIN duyệt yêu cầu đã lưu từ quy trình cũ | `restoreForReturnedOrder`, nhả coupon, đảo điểm loyalty (`REVERSE_ORDER`); nếu `PAID` cộng StoreCredit + `PaymentStatus.REFUNDED` |

Chủ đơn hủy trực tiếp qua `POST /api/v1/me/orders/{id}/cancel` ở `PENDING_PAYMENT` hoặc `WAITING_CONFIRMATION`. Tại `CONFIRMED` hoặc `PACKING`, cả ba phương thức thanh toán dùng `refund-request`. Hệ thống khóa đơn bằng `orders.refund_hold` trong thời gian chờ duyệt và nhả khóa khi từ chối. Các trạng thái khác trả `409 REFUND_NOT_ALLOWED_FOR_STATUS` khi khách gửi yêu cầu mới. Mỗi lần chuyển trạng thái lưu `from_status`, `to_status`, `changed_by_user_id` và `changed_at`.

## Hủy và payment callback đồng thời

Hủy khóa order, đọc trạng thái từ `payments` nếu có rồi chuyển CANCELLED, release coupon và gọi inventory restore đúng một lần. Callback khóa payment rồi order. Nếu payment đã PAID, hủy online bị chặn. Nếu hủy commit trước, callback vẫn lưu transaction nhận được nhưng không hồi sinh order đã CANCELLED; trường hợp cần đối soát phải được xử lý ở service vì ERD không có cột `reconciliation_status`.

## Thanh toán

Module thanh toán quản lý trạng thái `PENDING`/`PAID`/`FAILED`/`CANCELLED`/`REFUNDED` trong `payments`. `orders.payment_method` ghi lại phương thức khách đã chọn lúc đặt hàng. Thu tiền COD qua `PUT /api/v1/payments/cod` cập nhật `payments.status` thành `PAID` đồng thời lưu `collected_by_user_id` và `collected_at` (migration V20).

Online: payment kiểm tra order và số tiền → tạo attempt PENDING có idempotency key → commit → gọi provider/mô phỏng ngoài transaction → callback xác minh → ghi kết quả và thông báo order service trong cùng transaction. Trạng thái `REFUNDED` chặn khởi tạo phiên thanh toán VNPay mới và không bị ghi đè bởi callback `FAILED` trễ; callback FAILED lặp hoặc đến sau PAID không làm PAID lùi về FAILED. Payment attempt thứ hai thành công phải giữ record và đưa vào đối soát thay vì ghi đè lịch sử.

Chủ đơn ở `CONFIRMED` hoặc `PACKING` gửi `refund-request` cho cả `COD`, `VNPAY` và `STORE_CREDIT`, kèm lý do 1–1.000 ký tự và tối đa 3 ảnh tùy chọn. Khi `ADMIN` duyệt qua `PUT /api/v1/admin/refund-requests/{id}/decision`, server khóa đơn và xử lý theo trạng thái hiện tại. Các nhánh `DELIVERY_FAILED` và `DELIVERED` tiếp tục phục vụ yêu cầu đã lưu từ quy trình cũ.
- Nếu đơn đang `SHIPPING`: chặn duyệt (`409 REFUND_ORDER_STATUS_CHANGED`).
- Nếu đơn ở `CONFIRMED`, `PACKING`, `DELIVERY_FAILED`: chuyển đơn sang `CANCELLED`, gọi `restoreForOrder` và `couponService.releaseForOrder`, phát `OrderCancelledEvent(orderId, false)`. Với COD `PENDING`, payment chuyển `CANCELLED` và không cộng StoreCredit; với đơn đã `PAID` (`VNPAY`/`STORE_CREDIT`), cộng StoreCredit và đặt `PaymentStatus.REFUNDED` (`creditedToStoreCredit = true`).
- Nếu đơn ở `DELIVERED`: chuyển đơn sang `RETURNED`, gọi `restoreForReturnedOrder`, `couponService.releaseForOrder`, và đảo điểm thưởng qua `LoyaltyService.reversePointsForReturnedOrder` (`LoyaltyTransactionType.REVERSE_ORDER`, key `REVERSE_ORDER_{orderId}`, giới hạn theo `Math.min(pointsBalance, earnedPoints)` để số dư và `totalEarned` không âm). Nếu payment đã `PAID`, cộng StoreCredit và đặt `PaymentStatus.REFUNDED`.
- Khi từ chối, lưu lý do trên yêu cầu và gọi `releaseRefundHold(orderId)` để đặt `orders.refund_hold = false`.

Checkout bằng StoreCredit trừ số tiền cuối cùng sau mã giảm giá, ghi giao dịch và tạo payment PAID. Đơn bắt đầu ở CONFIRMED. Nếu số dư thiếu, checkout rollback đơn hàng, tồn kho, coupon và giỏ hàng. Khi một yêu cầu hoàn tiền đã duyệt theo quy trình cũ, hệ thống giữ nguyên kết quả và lịch sử.

## Nhập hàng

STAFF/ADMIN tạo phiếu DRAFT cho supplier (`ACTIVE`/`INACTIVE`) và các variant. Khi nhận (`PurchaseOrderServiceImpl.receivePurchaseOrder`): khóa phiếu → gọi `InventoryService.receivePurchase(...)` trước (trả về `List<PurchaseStockReceipt>` gồm các dòng thực tế đã cộng kho) → kiểm tra `OVER_RECEIVE` trong cùng transaction, bỏ qua cộng dồn `received_quantity` nếu là replay idempotent toàn phần → cập nhật `PARTIALLY_RECEIVED` hoặc `RECEIVED` → commit. Phiếu `PARTIALLY_RECEIVED` có thể đóng bằng `POST /api/v1/staff/purchase-orders/{id}/close` để chuyển sang `CLOSED`; phiếu `CLOSED` từ chối receive và cancel (`INVALID_PO_STATE`). DRAFT có thể CANCELLED; RECEIVED không chỉnh sửa trực tiếp. Một dòng lỗi rollback cả phiếu.

## Coupon và review

Coupon preview không giữ lượt. Checkout kiểm tra lại dưới khóa và reserve usage; hủy hợp lệ, trả hàng (`RETURNED`) hoặc hết hạn tự động giải phóng lượt dùng qua `CouponService.releaseForOrder` (đã bỏ endpoint release thủ công `PUT /api/v1/admin/coupon-usages/{id}/release`). Review chỉ tạo khi order item thuộc actor và đơn DELIVERED; unique order_item_id bảo vệ hai request đồng thời. Review không quyết định lại trạng thái đơn; kiểm duyệt ẩn/hiện (`PATCH /api/v1/staff/reviews/{reviewId}/visibility`) lưu `moderated_by_user_id`, `moderated_at` và `moderation_note` (≤ 500 ký tự, migration V20).
